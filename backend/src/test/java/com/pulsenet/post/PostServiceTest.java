package com.pulsenet.post;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pulsenet.common.cache.CacheInvalidator;
import com.pulsenet.common.events.DomainEvent.UsersMentioned;
import com.pulsenet.exception.ApiException;
import com.pulsenet.media.MediaService;
import com.pulsenet.post.PostDtos.CreatePostRequest;
import com.pulsenet.post.PostDtos.CreateReplyRequest;
import com.pulsenet.user.User;
import com.pulsenet.user.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
class PostServiceTest {

  private static final long OWNER = 1;
  private static final long OTHER = 2;
  private static final long POST = 100;
  private static final Instant NOW = Instant.parse("2026-06-01T10:00:00Z");

  @Mock PostRepository posts;
  @Mock PostQueries queries;
  @Mock PostWriteRepository writes;
  @Mock PostReader reader;
  @Mock PostRemoval removal;
  @Mock UserRepository users;
  @Mock MediaService media;
  @Mock CacheInvalidator invalidator;
  @Mock ApplicationEventPublisher events;

  private PostService service;

  @BeforeEach
  void setUp() {
    service =
        new PostService(
            posts,
            queries,
            writes,
            reader,
            removal,
            users,
            media,
            invalidator,
            events,
            Clock.fixed(NOW, ZoneOffset.UTC));
  }

  private static Post postBy(long authorId) {
    User author = mock(User.class);
    when(author.getId()).thenReturn(authorId);
    return Post.topLevel(author, "before", null, NOW);
  }

  @Test
  void onlyTheAuthorMayEdit() {
    Post post = postBy(OWNER);
    when(posts.findById(POST)).thenReturn(Optional.of(post));
    assertThatThrownBy(() -> service.edit(OTHER, POST, "after"))
        .isInstanceOfSatisfying(
            ApiException.class, e -> assertThat(e.code()).isEqualTo("FORBIDDEN"));
    assertThat(post.getContent()).isEqualTo("before");
    verify(posts, never()).saveAndFlush(any());
  }

  @Test
  void editingUpdatesTextTimestampAndTags() {
    Post post = postBy(OWNER);
    when(posts.findById(POST)).thenReturn(Optional.of(post));
    when(reader.byIds(List.of(POST), OWNER)).thenReturn(List.of(mock(PostResponse.class)));
    service.edit(OWNER, POST, "after #java");
    assertThat(post.getContent()).isEqualTo("after #java");
    assertThat(post.getEditedAt()).isEqualTo(NOW);
    verify(writes).replaceHashtags(POST, Set.of("java"));
  }

  @Test
  void onlyTheAuthorMayDelete() {
    when(queries.findVisible(POST, OTHER))
        .thenReturn(Optional.of(new PostRef(POST, OWNER, "owner", null, null, null)));
    assertThatThrownBy(() -> service.delete(OTHER, POST)).isInstanceOf(ApiException.class);
    verify(removal, never()).remove(any());
  }

  @Test
  void emptyPostIsRejectedBeforeTouchingTheDatabase() {
    assertThatThrownBy(() -> service.create(OWNER, new CreatePostRequest("  ", null, null)))
        .isInstanceOfSatisfying(
            ApiException.class, e -> assertThat(e.code()).isEqualTo("EMPTY_POST"));
    verify(posts, never()).saveAndFlush(any());
  }

  @Test
  void replyingToAnInvisiblePostIsNotFound() {
    when(queries.findVisible(POST, OWNER)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.reply(OWNER, POST, new CreateReplyRequest("hi", null)))
        .isInstanceOfSatisfying(
            ApiException.class, e -> assertThat(e.code()).isEqualTo("NOT_FOUND"));
  }

  @Test
  void parentAuthorIsNotNotifiedTwiceWhenAlsoMentioned() {
    User author = mock(User.class);
    when(users.findById(OWNER)).thenReturn(Optional.of(author));
    when(queries.findVisible(POST, OWNER))
        .thenReturn(Optional.of(new PostRef(POST, OTHER, "other", null, null, null)));
    Post saved = mock(Post.class);
    when(saved.getId()).thenReturn(101L);
    when(saved.getContent()).thenReturn("@other @third @me hello");
    when(posts.saveAndFlush(any())).thenReturn(saved);
    when(writes.replaceMentions(anyLong(), any())).thenReturn(Set.of(OTHER, 3L, OWNER));
    when(reader.byIds(List.of(101L), OWNER)).thenReturn(List.of(mock(PostResponse.class)));

    service.reply(OWNER, POST, new CreateReplyRequest("@other @third @me hello", null));

    ArgumentCaptor<Object> published = ArgumentCaptor.forClass(Object.class);
    verify(events, org.mockito.Mockito.times(2)).publishEvent(published.capture());
    UsersMentioned mentioned =
        published.getAllValues().stream()
            .filter(UsersMentioned.class::isInstance)
            .map(UsersMentioned.class::cast)
            .findFirst()
            .orElseThrow();
    assertThat(mentioned.userIds()).containsExactly(3L);
  }

  @Test
  void repliesInheritTheRootOfTheConversation() {
    PostRef nested = new PostRef(55, OTHER, "other", 44L, 33L, null);
    Post reply = Post.reply(mock(User.class), "x", nested, NOW);
    assertThat(reply.getParentId()).isEqualTo(55);
    assertThat(reply.getRootId()).isEqualTo(33);
    PostRef root = new PostRef(33, OTHER, "other", null, null, null);
    assertThat(Post.reply(mock(User.class), "x", root, NOW).getRootId()).isEqualTo(33);
  }
}
