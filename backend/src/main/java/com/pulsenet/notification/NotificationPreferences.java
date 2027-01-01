package com.pulsenet.notification;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A missing row means that everything is switched on. */
@Entity
@Table(name = "notification_preferences")
public class NotificationPreferences {

  @Id private Long userId;
  private boolean follows = true;
  private boolean likes = true;
  private boolean replies = true;
  private boolean reposts = true;
  private boolean mentions = true;

  protected NotificationPreferences() {}

  NotificationPreferences(Long userId) {
    this.userId = userId;
  }

  void apply(PreferencesDto dto) {
    follows = dto.follows();
    likes = dto.likes();
    replies = dto.replies();
    reposts = dto.reposts();
    mentions = dto.mentions();
  }

  PreferencesDto toDto() {
    return new PreferencesDto(follows, likes, replies, reposts, mentions);
  }

  public record PreferencesDto(
      boolean follows, boolean likes, boolean replies, boolean reposts, boolean mentions) {}
}
