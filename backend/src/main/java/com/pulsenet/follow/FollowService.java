package com.pulsenet.follow;

import com.pulsenet.common.cache.CacheInvalidator;
import com.pulsenet.common.cache.CacheNames;
import com.pulsenet.common.events.DomainEvent.UserFollowed;
import com.pulsenet.common.sql.Sql;
import com.pulsenet.common.web.CursorPage;
import com.pulsenet.exception.ApiException;
import com.pulsenet.follow.FollowRepository.ListedUser;
import com.pulsenet.follow.FollowRepository.Member;
import com.pulsenet.notification.NotificationRepository;
import com.pulsenet.profile.ProfileDtos.Relationship;
import com.pulsenet.profile.ProfileQueries;
import com.pulsenet.profile.ProfileService;
import com.pulsenet.profile.UserSummary;
import java.util.List;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FollowService {

  private static final int MAX_BLOCK_LIST = 200;

  private final FollowRepository repository;
  private final ProfileQueries profileQueries;
  private final ProfileService profiles;
  private final NotificationRepository notifications;
  private final CacheInvalidator invalidator;
  private final ApplicationEventPublisher events;

  public FollowService(
      FollowRepository repository,
      ProfileQueries profileQueries,
      ProfileService profiles,
      NotificationRepository notifications,
      CacheInvalidator invalidator,
      ApplicationEventPublisher events) {
    this.repository = repository;
    this.profileQueries = profileQueries;
    this.profiles = profiles;
    this.notifications = notifications;
    this.invalidator = invalidator;
    this.events = events;
  }

  /** Idempotent: counters and the notification change only when a row was really inserted. */
  @Transactional
  public Relationship follow(long followerId, long followeeId) {
    List<Member> members = requireOther(followerId, followeeId, "You cannot follow yourself.");
    if (repository.blockExists(followerId, followeeId)) {
      throw ApiException.forbidden("You cannot follow this account.");
    }
    if (repository.insertFollow(followerId, followeeId)) {
      repository.adjustCounts(followerId, followeeId, 1);
      evictProfiles(members);
      events.publishEvent(new UserFollowed(followerId, followeeId));
    }
    return relationship(followerId, followeeId);
  }

  @Transactional
  public Relationship unfollow(long followerId, long followeeId) {
    List<Member> members = requireOther(followerId, followeeId, "You cannot unfollow yourself.");
    if (repository.deleteFollow(followerId, followeeId)) {
      repository.adjustCounts(followerId, followeeId, -1);
      evictProfiles(members);
    }
    return relationship(followerId, followeeId);
  }

  /** Blocking also ends both follow relationships and removes mutual notifications. */
  @Transactional
  public Relationship block(long blockerId, long blockedId) {
    List<Member> members = requireOther(blockerId, blockedId, "You cannot block yourself.");
    if (repository.insertBlock(blockerId, blockedId)) {
      if (repository.deleteFollow(blockerId, blockedId)) {
        repository.adjustCounts(blockerId, blockedId, -1);
      }
      if (repository.deleteFollow(blockedId, blockerId)) {
        repository.adjustCounts(blockedId, blockerId, -1);
      }
      notifications.deleteBetween(blockerId, blockedId);
      evictProfiles(members);
    }
    return new Relationship(false, false, false, true);
  }

  @Transactional
  public Relationship unblock(long blockerId, long blockedId) {
    repository.deleteBlock(blockerId, blockedId);
    return relationship(blockerId, blockedId);
  }

  public CursorPage<UserSummary> followers(String username, Long viewerId, Long cursor, int limit) {
    long userId = profiles.requireVisible(username, viewerId).id();
    List<ListedUser> rows =
        repository.followers(userId, Sql.viewer(viewerId), from(cursor), limit + 1);
    return CursorPage.of(rows, limit, ListedUser::cursor).map(ListedUser::user);
  }

  public CursorPage<UserSummary> following(String username, Long viewerId, Long cursor, int limit) {
    long userId = profiles.requireVisible(username, viewerId).id();
    List<ListedUser> rows =
        repository.following(userId, Sql.viewer(viewerId), from(cursor), limit + 1);
    return CursorPage.of(rows, limit, ListedUser::cursor).map(ListedUser::user);
  }

  public List<UserSummary> blocked(long userId) {
    return repository.blockedBy(userId, MAX_BLOCK_LIST);
  }

  public List<UserSummary> suggestions(long userId, int limit) {
    return repository.suggestions(userId, limit);
  }

  private List<Member> requireOther(long self, long other, String selfMessage) {
    if (self == other) {
      throw ApiException.badRequest("SELF_REFERENCE", selfMessage);
    }
    List<Member> members = repository.findActive(self, other);
    if (members.stream().noneMatch(member -> member.id() == other)) {
      throw ApiException.notFound("User");
    }
    return members;
  }

  private Relationship relationship(long viewerId, long userId) {
    return profileQueries
        .findRelationship(viewerId, userId)
        .orElse(new Relationship(false, false, false, false));
  }

  private void evictProfiles(List<Member> members) {
    members.forEach(member -> invalidator.evict(CacheNames.PROFILES, member.username()));
  }

  private static long from(Long cursor) {
    return cursor == null ? Long.MAX_VALUE : cursor;
  }
}
