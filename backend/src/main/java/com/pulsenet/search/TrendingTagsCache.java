package com.pulsenet.search;

import com.pulsenet.common.cache.CacheNames;
import java.time.Clock;
import java.time.Duration;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;

@Component
public class TrendingTagsCache {

  static final int SIZE = 20;
  private static final Duration WINDOW = Duration.ofDays(7);

  private final SearchRepository repository;
  private final Clock clock;

  public TrendingTagsCache(SearchRepository repository, Clock clock) {
    this.repository = repository;
    this.clock = clock;
  }

  @Cacheable(cacheNames = CacheNames.TRENDING_HASHTAGS, key = "'global'")
  public TrendingTags get() {
    return new TrendingTags(repository.trendingTags(clock.instant().minus(WINDOW), SIZE));
  }
}
