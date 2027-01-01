package com.pulsenet.common.cache;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Evicts cache entries after the surrounding transaction commits.
 *
 * <p>Evicting earlier would let a concurrent reader re-populate the cache with the old row. A tiny
 * window remains (read before commit, write after eviction); the TTL bounds it.
 */
@Component
public class CacheInvalidator {

  private static final Logger log = LoggerFactory.getLogger(CacheInvalidator.class);

  private final CacheManager cacheManager;

  public CacheInvalidator(CacheManager cacheManager) {
    this.cacheManager = cacheManager;
  }

  public void evict(String cacheName, Object key) {
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.registerSynchronization(
          new TransactionSynchronization() {
            @Override
            public void afterCommit() {
              evictNow(cacheName, key);
            }
          });
    } else {
      evictNow(cacheName, key);
    }
  }

  private void evictNow(String cacheName, Object key) {
    try {
      Cache cache = cacheManager.getCache(cacheName);
      if (cache != null) {
        cache.evict(key);
      }
    } catch (RuntimeException e) {
      // The write has already committed; a stale entry expires with its TTL.
      log.warn("Could not evict {}:{} - {}", cacheName, key, e.toString());
    }
  }
}
