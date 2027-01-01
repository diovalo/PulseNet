package com.pulsenet.moderation;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface ReportRepository extends JpaRepository<Report, Long> {

  /** Two moderators deciding the same report are serialised here. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select r from Report r where r.id = :id")
  Optional<Report> findForUpdate(Long id);

  boolean existsByReporterIdAndReportedUserIdAndPostIdAndStatus(
      Long reporterId, Long reportedUserId, Long postId, ReportStatus status);

  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query(
      """
      update Report r set r.status = com.pulsenet.moderation.ReportStatus.DISMISSED,
        r.resolvedBy = :moderator, r.resolvedAt = :now
      where r.id = :id
      """)
  void dismiss(Long id, Long moderator, Instant now);

  /** One removal answers every open report about the same post. */
  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query(
      """
      update Report r set r.status = com.pulsenet.moderation.ReportStatus.ACTIONED,
        r.resolvedBy = :moderator, r.resolvedAt = :now
      where r.postId = :postId and r.status = com.pulsenet.moderation.ReportStatus.OPEN
      """)
  void actionAllForPost(Long postId, Long moderator, Instant now);

  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query(
      """
      update Report r set r.status = com.pulsenet.moderation.ReportStatus.ACTIONED,
        r.resolvedBy = :moderator, r.resolvedAt = :now
      where r.reportedUserId = :userId and r.status = com.pulsenet.moderation.ReportStatus.OPEN
      """)
  void actionAllForUser(Long userId, Long moderator, Instant now);
}
