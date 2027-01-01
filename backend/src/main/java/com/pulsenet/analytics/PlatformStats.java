package com.pulsenet.analytics;

import java.time.LocalDate;
import java.util.List;

public record PlatformStats(
    long registeredUsers,
    long seededUsers,
    long suspendedUsers,
    long posts,
    long replies,
    long likes,
    long reposts,
    long follows,
    long openReports,
    int connectedClients,
    List<DailyPosts> postsPerDay) {

  public record DailyPosts(LocalDate day, long posts) {}
}
