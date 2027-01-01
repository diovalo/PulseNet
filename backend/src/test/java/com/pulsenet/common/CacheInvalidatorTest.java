package com.pulsenet.common;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pulsenet.common.cache.CacheInvalidator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class CacheInvalidatorTest {

  private final CacheManager manager = mock(CacheManager.class);
  private final Cache cache = mock(Cache.class);
  private final CacheInvalidator invalidator = new CacheInvalidator(manager);

  @BeforeEach
  void setUp() {
    when(manager.getCache("posts")).thenReturn(cache);
  }

  @Test
  void waitsForTheCommit() {
    TransactionSynchronizationManager.initSynchronization();
    try {
      invalidator.evict("posts", 1L);
      verify(cache, never()).evict(1L);
      TransactionSynchronizationManager.getSynchronizations()
          .forEach(TransactionSynchronization::afterCommit);
      verify(cache).evict(1L);
    } finally {
      TransactionSynchronizationManager.clearSynchronization();
    }
  }

  @Test
  void rolledBackTransactionEvictsNothing() {
    TransactionSynchronizationManager.initSynchronization();
    try {
      invalidator.evict("posts", 1L);
      TransactionSynchronizationManager.getSynchronizations()
          .forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));
      verify(cache, never()).evict(1L);
    } finally {
      TransactionSynchronizationManager.clearSynchronization();
    }
  }

  @Test
  void redisFailureDoesNotBreakAFinishedRequest() {
    doThrow(new IllegalStateException("redis down")).when(cache).evict(1L);
    assertThatCode(() -> invalidator.evict("posts", 1L)).doesNotThrowAnyException();
  }
}
