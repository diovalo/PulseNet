package com.pulsenet.interaction;

import com.pulsenet.common.cache.CacheInvalidator;
import com.pulsenet.common.cache.CacheNames;
import com.pulsenet.common.events.DomainEvent.PostLiked;
import com.pulsenet.common.events.DomainEvent.PostReposted;
import com.pulsenet.interaction.InteractionRepository.Engagement;
import com.pulsenet.post.PostRef;
import com.pulsenet.post.PostService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** All operations are idempotent: repeating one never changes a counter twice. */
@Service
public class InteractionService {

  private final InteractionRepository repository;
  private final PostService posts;
  private final CacheInvalidator invalidator;
  private final ApplicationEventPublisher events;

  public InteractionService(
      InteractionRepository repository,
      PostService posts,
      CacheInvalidator invalidator,
      ApplicationEventPublisher events) {
    this.repository = repository;
    this.posts = posts;
    this.invalidator = invalidator;
    this.events = events;
  }

  @Transactional
  public Engagement like(long userId, long postId) {
    PostRef post = posts.requireVisible(postId, userId);
    if (repository.like(userId, postId)) {
      repository.adjustLikeCount(postId, 1);
      invalidator.evict(CacheNames.POSTS, postId);
      events.publishEvent(new PostLiked(userId, postId, post.authorId()));
    }
    return repository.engagement(userId, postId);
  }

  @Transactional
  public Engagement unlike(long userId, long postId) {
    posts.requireVisible(postId, userId);
    if (repository.unlike(userId, postId)) {
      repository.adjustLikeCount(postId, -1);
      invalidator.evict(CacheNames.POSTS, postId);
    }
    return repository.engagement(userId, postId);
  }

  @Transactional
  public Engagement repost(long userId, long postId) {
    PostRef post = posts.requireVisible(postId, userId);
    if (repository.repost(userId, postId)) {
      repository.adjustRepostCount(postId, 1);
      invalidator.evict(CacheNames.POSTS, postId);
      events.publishEvent(new PostReposted(userId, postId, post.authorId()));
    }
    return repository.engagement(userId, postId);
  }

  @Transactional
  public Engagement undoRepost(long userId, long postId) {
    posts.requireVisible(postId, userId);
    if (repository.undoRepost(userId, postId)) {
      repository.adjustRepostCount(postId, -1);
      invalidator.evict(CacheNames.POSTS, postId);
    }
    return repository.engagement(userId, postId);
  }
}
