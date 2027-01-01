package com.pulsenet.moderation;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.Immutable;

/** Audit entry. Immutable here and, through a trigger, in the database. */
@Entity
@Immutable
@Table(name = "moderation_actions")
public class ModerationAction {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false)
  private Long moderatorId;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private ModerationActionType action;

  @Column(nullable = false)
  private Long targetUserId;

  private Long targetPostId;
  private Long reportId;

  @Column(nullable = false)
  private String note;

  @Column(nullable = false)
  private Instant createdAt;

  protected ModerationAction() {}

  public ModerationAction(
      Long moderatorId,
      ModerationActionType action,
      Long targetUserId,
      Long targetPostId,
      Long reportId,
      String note,
      Instant createdAt) {
    this.moderatorId = moderatorId;
    this.action = action;
    this.targetUserId = targetUserId;
    this.targetPostId = targetPostId;
    this.reportId = reportId;
    this.note = note;
    this.createdAt = createdAt;
  }
}
