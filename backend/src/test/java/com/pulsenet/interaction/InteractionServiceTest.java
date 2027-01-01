package com.pulsenet.interaction;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.pulsenet.common.cache.CacheInvalidator;
import com.pulsenet.common.events.DomainEvent.PostLiked;
import com.pulsenet.common.events.DomainEvent.PostReposted;
import com.pulsenet.exception.ApiException;
import com.pulsenet.post.PostRef;
import com.pulsenet.post.PostService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
class InteractionServiceTest {

  private static final PostRef POST = new PostRef(7, 2, "author", null, null, null);

  @Mock InteractionRepository repository;
  @Mock PostService posts;
  @Mock CacheInvalidator invalidator;
  @Mock ApplicationEventPublisher events;
  @InjectMocks InteractionService service;

  @Test
  void firstLikeCountsAndPublishes() {
    when(posts.requireVisible(7, 1L)).thenReturn(POST);
    when(repository.like(1, 7)).thenReturn(true);
    service.like(1, 7);
    verify(repository).adjustLikeCount(7, 1);
    verify(events).publishEvent(new PostLiked(1, 7, 2));
  }

  @Test
  void repeatedLikeChangesNothing() {
    when(posts.requireVisible(7, 1L)).thenReturn(POST);
    when(repository.like(1, 7)).thenReturn(false);
    service.like(1, 7);
    verify(repository, never()).adjustLikeCount(anyLong(), anyInt());
    verifyNoInteractions(events, invalidator);
  }

  @Test
  void unlikeWithoutLikeDoesNotDecrement() {
    when(posts.requireVisible(7, 1L)).thenReturn(POST);
    when(repository.unlike(1, 7)).thenReturn(false);
    service.unlike(1, 7);
    verify(repository, never()).adjustLikeCount(anyLong(), anyInt());
  }

  @Test
  void repostAndUndoMoveTheCounterByOne() {
    when(posts.requireVisible(7, 1L)).thenReturn(POST);
    when(repository.repost(1, 7)).thenReturn(true);
    when(repository.undoRepost(1, 7)).thenReturn(true);
    service.repost(1, 7);
    service.undoRepost(1, 7);
    verify(repository).adjustRepostCount(7, 1);
    verify(repository).adjustRepostCount(7, -1);
    verify(events).publishEvent(new PostReposted(1, 7, 2));
  }

  @Test
  void invisiblePostCannotBeLiked() {
    when(posts.requireVisible(7, 1L)).thenThrow(ApiException.notFound("Post"));
    assertThatThrownBy(() -> service.like(1, 7)).isInstanceOf(ApiException.class);
    verify(repository, never()).like(anyLong(), anyLong());
    verify(events, never()).publishEvent(any());
  }
}
