package com.pulsenet.notification;

/** {@code preference} is the column that switches this type on or off. */
public enum NotificationType {
  FOLLOW("follows"),
  LIKE("likes"),
  REPLY("replies"),
  REPOST("reposts"),
  QUOTE("reposts"),
  MENTION("mentions");

  private final String preference;

  NotificationType(String preference) {
    this.preference = preference;
  }

  String preference() {
    return preference;
  }
}
