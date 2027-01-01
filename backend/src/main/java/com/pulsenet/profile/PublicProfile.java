package com.pulsenet.profile;

import java.time.Instant;

/** The viewer-independent part of a profile. This is what the cache holds. */
public record PublicProfile(
    long id,
    String username,
    String displayName,
    String bio,
    String location,
    String website,
    String avatarUrl,
    String coverUrl,
    int followerCount,
    int followingCount,
    int postCount,
    Instant joinedAt) {}
