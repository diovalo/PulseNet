package com.pulsenet.feed;

import com.pulsenet.common.cache.CacheNames;
import com.pulsenet.post.TrendingSnapshot;
import java.time.Clock;
import java.time.Duration;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;

/** The ranking is the same for everybody and expensive to compute: an ideal cache entry. */
@Component
public class TrendingCache {

  static final int SNAPSHOT_SIZE = 200;
  private static final Duration WINDOW = Duration.ofDays(7);

  private final FeedRepository repository;
  private final Clock clock;

  public TrendingCache(FeedRepository repository, Clock clock) {
    this.repository = repository;
    this.clock = clock;
  }

  @Cacheable(cacheNames = CacheNames.TRENDING_POSTS, key = "'global'")
  public TrendingSnapshot snapshot() {
    return new TrendingSnapshot(repository.trending(clock.instant().minus(WINDOW), SNAPSHOT_SIZE));
  }
}
