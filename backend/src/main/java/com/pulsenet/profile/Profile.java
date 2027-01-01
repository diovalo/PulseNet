package com.pulsenet.profile;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.util.UUID;
import org.springframework.data.domain.Persistable;

/**
 * Public face of a user.
 *
 * <p>The counters are maintained with atomic SQL increments elsewhere. They are read-only here, so
 * that saving an edited profile can never overwrite a concurrent increment.
 */
@Entity
@Table(name = "profiles")
public class Profile implements Persistable<Long> {

  @Id private Long userId;

  @Column(nullable = false)
  private String displayName;

  @Column(nullable = false)
  private String bio = "";

  @Column(nullable = false)
  private String location = "";

  @Column(nullable = false)
  private String website = "";

  private UUID avatarMediaId;
  private UUID coverMediaId;

  @Column(insertable = false, updatable = false)
  private int followerCount;

  @Column(insertable = false, updatable = false)
  private int followingCount;

  @Column(insertable = false, updatable = false)
  private int postCount;

  @Transient private boolean persisted;

  protected Profile() {}

  public Profile(Long userId, String displayName) {
    this.userId = userId;
    this.displayName = displayName;
  }

  public void edit(String displayName, String bio, String location, String website) {
    this.displayName = displayName;
    this.bio = bio;
    this.location = location;
    this.website = website;
  }

  public void changeAvatar(UUID mediaId) {
    this.avatarMediaId = mediaId;
  }

  public void changeCover(UUID mediaId) {
    this.coverMediaId = mediaId;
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
  public Long getId() {
    return userId;
  }

  public String getDisplayName() {
    return displayName;
  }

  public UUID getAvatarMediaId() {
    return avatarMediaId;
  }
}
