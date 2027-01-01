package com.pulsenet.auth;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Persistable;

/** One issued refresh token. Tokens that descend from the same sign-in share a family id. */
@Entity
@Table(name = "refresh_sessions")
public class RefreshSession implements Persistable<UUID> {

  @Id private UUID id;

  @Column(nullable = false, updatable = false)
  private Long userId;

  @Column(nullable = false, updatable = false)
  private UUID familyId;

  @Column(nullable = false, updatable = false)
  private String tokenHash;

  @Column(updatable = false)
  private String userAgent;

  @Column(updatable = false)
  private String ipAddress;

  @Column(nullable = false, updatable = false)
  private Instant createdAt;

  @Column(nullable = false, updatable = false)
  private Instant expiresAt;

  private Instant rotatedAt;
  private Instant revokedAt;

  /** The id is assigned here, so Spring Data must be told to INSERT without a prior SELECT. */
  @Transient private boolean persisted;

  protected RefreshSession() {}

  public RefreshSession(
      Long userId,
      UUID familyId,
      String tokenHash,
      ClientInfo client,
      Instant createdAt,
      Instant expiresAt) {
    this.id = UUID.randomUUID();
    this.userId = userId;
    this.familyId = familyId;
    this.tokenHash = tokenHash;
    this.userAgent = client.userAgent();
    this.ipAddress = client.ipAddress();
    this.createdAt = createdAt;
    this.expiresAt = expiresAt;
  }

  public void markRotated(Instant now) {
    if (rotatedAt == null) {
      rotatedAt = now;
    }
  }

  public boolean isExpired(Instant now) {
    return !expiresAt.isAfter(now);
  }

  @PostLoad
  @PostPersist
  void markPersisted() {
    persisted = true;
  }

  @Override
  public boolean isNew() {
    return !persisted;
  }

  @Override
  public UUID getId() {
    return id;
  }

  public Long getUserId() {
    return userId;
  }

  public UUID getFamilyId() {
    return familyId;
  }

  public String getUserAgent() {
    return userAgent;
  }

  public String getIpAddress() {
    return ipAddress;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getExpiresAt() {
    return expiresAt;
  }

  public Instant getRotatedAt() {
    return rotatedAt;
  }

  public Instant getRevokedAt() {
    return revokedAt;
  }
}
