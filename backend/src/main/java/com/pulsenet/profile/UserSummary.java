package com.pulsenet.profile;

/** Compact user representation for lists. {@code following} is relative to the viewer. */
public record UserSummary(
    long id,
    String username,
    String displayName,
    String avatarUrl,
    String bio,
    boolean following,
    boolean isMe) {}
