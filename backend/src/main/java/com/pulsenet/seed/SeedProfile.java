package com.pulsenet.seed;

import java.util.Locale;

/** Sizes of the synthetic data sets. {@code posts} includes replies and quotes. */
public enum SeedProfile {
  SMALL(50, 500, 2_000, 12, 50),
  STANDARD(1_000, 10_000, 50_000, 25, 200),
  BENCHMARK(10_000, 100_000, 500_000, 40, 0);

  final int users;
  final int posts;
  final int interactions;
  final int averageFollows;

  /** How many of the most popular accounts get generated pictures. */
  final int usersWithImages;

  SeedProfile(int users, int posts, int interactions, int averageFollows, int usersWithImages) {
    this.users = users;
    this.posts = posts;
    this.interactions = interactions;
    this.averageFollows = averageFollows;
    this.usersWithImages = usersWithImages;
  }

  static SeedProfile parse(String name) {
    return valueOf(name.strip().toUpperCase(Locale.ROOT));
  }
}
