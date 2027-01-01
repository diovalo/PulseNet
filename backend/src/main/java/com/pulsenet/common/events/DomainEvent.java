package com.pulsenet.common.events;

import java.util.Set;

/**
 * Facts published inside the transaction that caused them. Synchronous listeners join that
 * transaction, so derived rows (notifications) commit or roll back together with the cause.
 */
public sealed interface DomainEvent {

  long actorId();

  record UserFollowed(long actorId, long followeeId) implements DomainEvent {}

  record PostLiked(long actorId, long postId, long authorId) implements DomainEvent {}

  record PostReposted(long actorId, long postId, long authorId) implements DomainEvent {}

  record PostReplied(long actorId, long replyId, long parentAuthorId) implements DomainEvent {}

  record PostQuoted(long actorId, long quoteId, long quotedAuthorId) implements DomainEvent {}

  record UsersMentioned(long actorId, long postId, Set<Long> userIds) implements DomainEvent {}
}
