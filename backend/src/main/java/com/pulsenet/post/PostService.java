package com.pulsenet.post;

import com.pulsenet.common.cache.CacheInvalidator;
import com.pulsenet.common.cache.CacheNames;
import com.pulsenet.common.events.DomainEvent.PostQuoted;
import com.pulsenet.common.events.DomainEvent.PostReplied;
import com.pulsenet.common.events.DomainEvent.UsersMentioned;
import com.pulsenet.common.web.CursorPage;
import com.pulsenet.exception.ApiException;
import com.pulsenet.media.MediaService;
import com.pulsenet.post.PostDtos.Attachment;
import com.pulsenet.post.PostDtos.CreatePostRequest;
import com.pulsenet.post.PostDtos.CreateReplyRequest;
import com.pulsenet.user.User;
import com.pulsenet.user.UserRepository;
import java.time.Clock;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PostService {

  private static final int MAX_THREAD_DEPTH = 50;

  private final PostRepository posts;
  private final PostQueries queries;
  private final PostWriteRepository writes;
  private final PostReader reader;
  private final PostRemoval removal;
  private final UserRepository users;
  private final MediaService media;
  private final CacheInvalidator invalidator;
  private final ApplicationEventPublisher events;
  private final Clock clock;

  public PostService(
      PostRepository posts,
      PostQueries queries,
      PostWriteRepository writes,
      PostReader reader,
      PostRemoval removal,
      UserRepository users,
      MediaService media,
      CacheInvalidator invalidator,
      ApplicationEventPublisher events,
      Clock clock) {
    this.posts = posts;
    this.queries = queries;
    this.writes = writes;
    this.reader = reader;
    this.removal = removal;
    this.users = users;
    this.media = media;
    this.invalidator = invalidator;
    this.events = events;
    this.clock = clock;
  }

  @Transactional
  public PostResponse create(long authorId, CreatePostRequest request) {
    requireContent(request.content(), request.media());
    PostRef quoted =
        request.quoteOfId() == null ? null : requireVisible(request.quoteOfId(), authorId);
    User author = requireUser(authorId);
    Post post =
        posts.saveAndFlush(
            Post.topLevel(author, request.content(), request.quoteOfId(), clock.instant()));
    writes.adjustAuthorPostCount(authorId, 1);
    invalidator.evict(CacheNames.PROFILES, author.getUsername());
    if (quoted != null) {
      writes.adjustQuoteCount(quoted.id(), 1);
      invalidator.evict(CacheNames.POSTS, quoted.id());
      events.publishEvent(new PostQuoted(authorId, post.getId(), quoted.authorId()));
    }
    attachDetails(post, authorId, request.media(), quoted == null ? null : quoted.authorId());
    return read(post.getId(), authorId);
  }

  @Transactional
  public PostResponse reply(long authorId, long parentId, CreateReplyRequest request) {
    requireContent(request.content(), request.media());
    PostRef parent = requireVisible(parentId, authorId);
    Post reply =
        posts.saveAndFlush(
            Post.reply(requireUser(authorId), request.content(), parent, clock.instant()));
    writes.adjustReplyCount(parentId, 1);
    invalidator.evict(CacheNames.POSTS, parentId);
    events.publishEvent(new PostReplied(authorId, reply.getId(), parent.authorId()));
    attachDetails(reply, authorId, request.media(), parent.authorId());
    return read(reply.getId(), authorId);
  }

  @Transactional
  public PostResponse edit(long userId, long postId, String content) {
    Post post =
        posts
            .findById(postId)
            .filter(p -> !p.isDeleted())
            .orElseThrow(() -> ApiException.notFound("Post"));
    if (!post.isWrittenBy(userId)) {
      throw ApiException.forbidden("You can only edit your own posts.");
    }
    post.edit(content, clock.instant());
    posts.saveAndFlush(post);
    writes.replaceHashtags(postId, PostText.hashtags(content));
    publishMentions(userId, postId, content, null);
    invalidator.evict(CacheNames.POSTS, postId);
    return read(postId, userId);
  }

  @Transactional
  public void delete(long userId, long postId) {
    PostRef post = requireVisible(postId, userId);
    if (post.authorId() != userId) {
      throw ApiException.forbidden("You can only delete your own posts.");
    }
    removal.remove(post);
  }

  public PostResponse get(long postId, Long viewerId) {
    return reader.one(postId, viewerId);
  }

  @Transactional(readOnly = true)
  public CursorPage<PostResponse> replies(long postId, Long viewerId, Long cursor, int limit) {
    requireVisible(postId, viewerId);
    long after = cursor == null ? 0 : cursor;
    List<Long> ids = queries.replyIds(postId, viewerId, after, limit + 1);
    CursorPage<Long> page = CursorPage.of(ids, limit, Long::longValue);
    return page.withItems(reader.byIds(page.items(), viewerId));
  }

  /** The chain of posts a reply answers to, oldest first. */
  @Transactional(readOnly = true)
  public List<PostResponse> ancestors(long postId, Long viewerId) {
    requireVisible(postId, viewerId);
    return reader.byIds(queries.ancestorIds(postId, MAX_THREAD_DEPTH), viewerId);
  }

  public PostRef requireVisible(long postId, Long viewerId) {
    return queries.findVisible(postId, viewerId).orElseThrow(() -> ApiException.notFound("Post"));
  }

  private static void requireContent(String content, List<Attachment> media) {
    if (content.isEmpty() && media.isEmpty()) {
      throw ApiException.badRequest("EMPTY_POST", "Write something or attach an image.");
    }
  }

  private User requireUser(long userId) {
    return users.findById(userId).orElseThrow(() -> ApiException.notFound("User"));
  }

  private void attachDetails(
      Post post, long authorId, List<Attachment> attachments, Long alreadyNotified) {
    if (!attachments.isEmpty()) {
      media.requireOwned(authorId, attachments.stream().map(Attachment::mediaId).toList());
      writes.attachMedia(post.getId(), attachments);
    }
    Set<String> tags = PostText.hashtags(post.getContent());
    if (!tags.isEmpty()) {
      writes.replaceHashtags(post.getId(), tags);
    }
    if (post.getContent().contains("@")) {
      publishMentions(authorId, post.getId(), post.getContent(), alreadyNotified);
    }
  }

  /** {@code alreadyNotified} gets a reply or quote notification and needs no second one. */
  private void publishMentions(long authorId, long postId, String content, Long alreadyNotified) {
    Set<Long> added = new HashSet<>(writes.replaceMentions(postId, PostText.mentions(content)));
    added.remove(alreadyNotified);
    added.remove(authorId);
    if (!added.isEmpty()) {
      events.publishEvent(new UsersMentioned(authorId, postId, added));
    }
  }

  private PostResponse read(long postId, long viewerId) {
    return reader.byIds(List.of(postId), viewerId).getFirst();
  }
}
