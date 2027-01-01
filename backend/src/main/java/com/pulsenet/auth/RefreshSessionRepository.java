package com.pulsenet.auth;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface RefreshSessionRepository extends JpaRepository<RefreshSession, UUID> {

  /** The row lock serialises concurrent refreshes that present the same token. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  Optional<RefreshSession> findByTokenHash(String tokenHash);

  @Query(
      """
      select s from RefreshSession s
      where s.userId = :userId and s.revokedAt is null and s.rotatedAt is null
        and s.expiresAt > :now
      order by s.createdAt desc
      """)
  List<RefreshSession> findLive(Long userId, Instant now);

  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query(
      """
      update RefreshSession s set s.revokedAt = :now
      where s.userId = :userId and s.familyId = :familyId and s.revokedAt is null
      """)
  int revokeFamily(Long userId, UUID familyId, Instant now);

  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query(
      "update RefreshSession s set s.revokedAt = :now where s.userId = :userId and s.revokedAt is"
          + " null")
  int revokeAll(Long userId, Instant now);

  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query(
      """
      update RefreshSession s set s.revokedAt = :now
      where s.userId = :userId and s.familyId <> :keep and s.revokedAt is null
      """)
  int revokeOthers(Long userId, UUID keep, Instant now);

  @Modifying
  @Query("delete from RefreshSession s where s.expiresAt < :before")
  int deleteExpired(Instant before);
}
