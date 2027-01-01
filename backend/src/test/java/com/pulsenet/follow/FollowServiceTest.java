package com.pulsenet.follow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.pulsenet.common.cache.CacheInvalidator;
import com.pulsenet.common.events.DomainEvent.UserFollowed;
import com.pulsenet.exception.ApiException;
import com.pulsenet.follow.FollowRepository.Member;
import com.pulsenet.notification.NotificationRepository;
import com.pulsenet.profile.ProfileDtos.Relationship;
import com.pulsenet.profile.ProfileQueries;
import com.pulsenet.profile.ProfileService;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
class FollowServiceTest {

  private static final List<Member> BOTH = List.of(new Member(1, "a"), new Member(2, "b"));

  @Mock FollowRepository repository;
  @Mock ProfileQueries profileQueries;
  @Mock ProfileService profiles;
  @Mock NotificationRepository notifications;
  @Mock CacheInvalidator invalidator;
  @Mock ApplicationEventPublisher events;
  @InjectMocks FollowService service;

  @Test
  void nobodyFollowsThemselves() {
    assertThatThrownBy(() -> service.follow(1, 1))
        .isInstanceOfSatisfying(
            ApiException.class, e -> assertThat(e.code()).isEqualTo("SELF_REFERENCE"));
    verifyNoInteractions(repository, events);
  }

  @Test
  void newFollowAdjustsCountersCachesAndPublishes() {
    when(repository.findActive(1, 2)).thenReturn(BOTH);
    when(repository.insertFollow(1, 2)).thenReturn(true);
    when(profileQueries.findRelationship(1, 2))
        .thenReturn(Optional.of(new Relationship(false, true, false, false)));
    assertThat(service.follow(1, 2).following()).isTrue();
    verify(repository).adjustCounts(1, 2, 1);
    verify(invalidator).evict("profiles", "a");
    verify(invalidator).evict("profiles", "b");
    verify(events).publishEvent(new UserFollowed(1, 2));
  }

  @Test
  void repeatedFollowHasNoSideEffects() {
    when(repository.findActive(1, 2)).thenReturn(BOTH);
    when(repository.insertFollow(1, 2)).thenReturn(false);
    when(profileQueries.findRelationship(1, 2)).thenReturn(Optional.empty());
    service.follow(1, 2);
    verify(repository, never()).adjustCounts(anyLong(), anyLong(), anyInt());
    verify(invalidator, never()).evict(anyString(), anyString());
    verifyNoInteractions(events);
  }

  @Test
  void blockedUsersCannotFollow() {
    when(repository.findActive(1, 2)).thenReturn(BOTH);
    when(repository.blockExists(1, 2)).thenReturn(true);
    assertThatThrownBy(() -> service.follow(1, 2)).isInstanceOf(ApiException.class);
    verify(repository, never()).insertFollow(anyLong(), anyLong());
  }

  @Test
  void inactiveOrUnknownUserIsNotFound() {
    when(repository.findActive(1, 2)).thenReturn(List.of(new Member(1, "a")));
    assertThatThrownBy(() -> service.follow(1, 2))
        .isInstanceOfSatisfying(
            ApiException.class, e -> assertThat(e.code()).isEqualTo("NOT_FOUND"));
  }

  @Test
  void blockingEndsBothFollowsAndRemovesNotifications() {
    when(repository.findActive(1, 2)).thenReturn(BOTH);
    when(repository.insertBlock(1, 2)).thenReturn(true);
    when(repository.deleteFollow(1, 2)).thenReturn(true);
    when(repository.deleteFollow(2, 1)).thenReturn(true);
    assertThat(service.block(1, 2).blocked()).isTrue();
    verify(repository).adjustCounts(1, 2, -1);
    verify(repository).adjustCounts(2, 1, -1);
    verify(notifications).deleteBetween(1, 2);
  }
}
