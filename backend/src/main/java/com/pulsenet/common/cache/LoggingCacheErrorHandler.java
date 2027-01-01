package com.pulsenet.common.cache;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.Cache;
import org.springframework.cache.interceptor.CacheErrorHandler;

/** Turns Redis failures into cache misses, so reads fall back to PostgreSQL. */
public class LoggingCacheErrorHandler implements CacheErrorHandler {

  private static final Logger log = LoggerFactory.getLogger(LoggingCacheErrorHandler.class);

  @Override
  public void handleCacheGetError(RuntimeException exception, Cache cache, Object key) {
    warn("get", cache, exception);
  }

  @Override
  public void handleCachePutError(
      RuntimeException exception, Cache cache, Object key, Object value) {
    warn("put", cache, exception);
  }

  @Override
  public void handleCacheEvictError(RuntimeException exception, Cache cache, Object key) {
    warn("evict", cache, exception);
  }

  @Override
  public void handleCacheClearError(RuntimeException exception, Cache cache) {
    warn("clear", cache, exception);
  }

  private static void warn(String operation, Cache cache, RuntimeException exception) {
    log.warn("Cache {} failed for '{}': {}", operation, cache.getName(), exception.toString());
  }
}
