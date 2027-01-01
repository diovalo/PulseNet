package com.pulsenet.media;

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

/** Metadata of a stored image. The bytes live in the media directory under {@code storageKey}. */
@Entity
@Table(name = "media")
public class Media implements Persistable<UUID> {

  @Id private UUID id;

  @Column(nullable = false, updatable = false)
  private Long ownerId;

  @Column(nullable = false, updatable = false)
  private String storageKey;

  @Column(nullable = false, updatable = false)
  private String contentType;

  @Column(nullable = false, updatable = false)
  private long sizeBytes;

  @Column(nullable = false, updatable = false)
  private int width;

  @Column(nullable = false, updatable = false)
  private int height;

  @Column(nullable = false, updatable = false)
  private Instant createdAt;

  @Transient private boolean persisted;

  protected Media() {}

  public Media(UUID id, Long ownerId, String storageKey, ProcessedImage image, Instant createdAt) {
    this.id = id;
    this.ownerId = ownerId;
    this.storageKey = storageKey;
    this.contentType = image.contentType();
    this.sizeBytes = image.bytes().length;
    this.width = image.width();
    this.height = image.height();
    this.createdAt = createdAt;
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

  public Long getOwnerId() {
    return ownerId;
  }

  public String getStorageKey() {
    return storageKey;
  }

  public String getContentType() {
    return contentType;
  }

  public long getSizeBytes() {
    return sizeBytes;
  }

  public int getWidth() {
    return width;
  }

  public int getHeight() {
    return height;
  }
}
