package com.pulsenet.notification;

import com.pulsenet.common.events.DomainEvent;
import com.pulsenet.common.events.DomainEvent.PostLiked;
import com.pulsenet.common.events.DomainEvent.PostQuoted;
import com.pulsenet.common.events.DomainEvent.PostReplied;
import com.pulsenet.common.events.DomainEvent.PostReposted;
import com.pulsenet.common.events.DomainEvent.UserFollowed;
import com.pulsenet.common.events.DomainEvent.UsersMentioned;
import com.pulsenet.notification.NotificationRepository.Addressed;
import com.pulsenet.notification.push.NotificationPublisher;
import java.util.Collection;
import java.util.List;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Two-step delivery. The row is written in the transaction that caused it: never lost, never
 * created for a rolled-back action. The live push happens after the commit and is best effort,
 * because a client that missed it reads the persisted row.
 */
@Component
public class NotificationListener {

  private final NotificationRepository repository;
  private final NotificationPublisher publisher;
  private final ApplicationEventPublisher events;

  public NotificationListener(
      NotificationRepository repository,
      NotificationPublisher publisher,
      ApplicationEventPublisher events) {
    this.repository = repository;
    this.publisher = publisher;
    this.events = events;
  }

  @EventListener
  @Transactional(propagation = Propagation.MANDATORY)
  public void persist(DomainEvent event) {
    switch (event) {
      case UserFollowed e ->
          create(NotificationType.FOLLOW, e.actorId(), null, List.of(e.followeeId()));
      case PostLiked e ->
          create(NotificationType.LIKE, e.actorId(), e.postId(), List.of(e.authorId()));
      case PostReposted e ->
          create(NotificationType.REPOST, e.actorId(), e.postId(), List.of(e.authorId()));
      case PostReplied e ->
          create(NotificationType.REPLY, e.actorId(), e.replyId(), List.of(e.parentAuthorId()));
      case PostQuoted e ->
          create(NotificationType.QUOTE, e.actorId(), e.quoteId(), List.of(e.quotedAuthorId()));
      case UsersMentioned e ->
          create(NotificationType.MENTION, e.actorId(), e.postId(), e.userIds());
    }
  }

  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void push(NotificationsCreated created) {
    created.notifications().forEach(publisher::publish);
  }

  private void create(
      NotificationType type, long actorId, Long postId, Collection<Long> recipientIds) {
    List<Long> ids = repository.create(type, actorId, postId, recipientIds);
    if (!ids.isEmpty()) {
      events.publishEvent(new NotificationsCreated(repository.load(ids)));
    }
  }

  record NotificationsCreated(List<Addressed> notifications) {}
}
