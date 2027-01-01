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

@Entity
@Table(name = "reports")
public class Report {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false, updatable = false)
  private Long reporterId;

  /** Null when the account itself was reported. */
  @Column(updatable = false)
  private Long postId;

  @Column(nullable = false, updatable = false)
  private Long reportedUserId;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, updatable = false)
  private ReportReason reason;

  @Column(nullable = false, updatable = false)
  private String details;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private ReportStatus status = ReportStatus.OPEN;

  private Long resolvedBy;
  private Instant resolvedAt;

  @Column(nullable = false, updatable = false)
  private Instant createdAt;

  protected Report() {}

  public Report(
      Long reporterId,
      Long postId,
      Long reportedUserId,
      ReportReason reason,
      String details,
      Instant now) {
    this.reporterId = reporterId;
    this.postId = postId;
    this.reportedUserId = reportedUserId;
    this.reason = reason;
    this.details = details;
    this.createdAt = now;
  }

  public Long getPostId() {
    return postId;
  }

  public Long getReportedUserId() {
    return reportedUserId;
  }

  public ReportStatus getStatus() {
    return status;
  }
}
