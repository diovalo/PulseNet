package com.pulsenet.security;

import com.pulsenet.config.PulseNetProperties;
import com.pulsenet.exception.ApiException;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Fixed-window limiter shared by all instances through Redis. When Redis is unavailable it falls
 * back to a per-instance counter: brute-force protection must not disappear with the cache.
 */
@Component
public class RateLimiter {

  private static final Logger log = LoggerFactory.getLogger(RateLimiter.class);

  /** INCR and EXPIRE in one atomic step, so a crash cannot leave a counter without expiry. */
  private static final RedisScript<Long> INCREMENT =
      new DefaultRedisScript<>(
          """
          local n = redis.call('INCR', KEYS[1])
          if n == 1 then redis.call('PEXPIRE', KEYS[1], ARGV[1]) end
          return n
          """,
          Long.class);

  private static final int MAX_LOCAL_KEYS = 10_000;

  private final StringRedisTemplate redis;
  private final PulseNetProperties.RateLimit settings;
  private final Clock clock;
  private final ConcurrentHashMap<String, Window> local = new ConcurrentHashMap<>();

  public RateLimiter(StringRedisTemplate redis, PulseNetProperties properties, Clock clock) {
    this.redis = redis;
    this.settings = properties.rateLimit();
    this.clock = clock;
  }

  public void check(String bucket, String client, int limit) {
    if (!settings.enabled()) {
      return;
    }
    long used = increment("pulsenet:v1:rate:" + bucket + ":" + client);
    if (used > limit) {
      throw new RateLimitedException(settings.window());
    }
  }

  private long increment(String key) {
    try {
      Long count =
          redis.execute(INCREMENT, List.of(key), Long.toString(settings.window().toMillis()));
      return count == null ? incrementLocally(key) : count;
    } catch (RuntimeException e) {
      log.warn("Rate limiter falls back to local counters: {}", e.toString());
      return incrementLocally(key);
    }
  }

  private long incrementLocally(String key) {
    long now = clock.millis();
    if (local.size() > MAX_LOCAL_KEYS) {
      local.values().removeIf(window -> window.endsAt() <= now);
    }
    return local
        .compute(
            key,
            (k, window) ->
                window == null || window.endsAt() <= now
                    ? new Window(1, now + settings.window().toMillis())
                    : new Window(window.count() + 1, window.endsAt()))
        .count();
  }

  private record Window(long count, long endsAt) {}

  /** 429; the exception handler adds Retry-After. */
  public static class RateLimitedException extends ApiException {
    private final Duration retryAfter;

    RateLimitedException(Duration retryAfter) {
      super(
          HttpStatus.TOO_MANY_REQUESTS,
          "RATE_LIMITED",
          "Too many attempts. Try again in a moment.");
      this.retryAfter = retryAfter;
    }

    public Duration retryAfter() {
      return retryAfter;
    }
  }
}
