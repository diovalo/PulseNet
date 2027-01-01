package com.pulsenet.security;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.pulsenet.config.PulseNetProperties;
import com.pulsenet.security.RateLimiter.RateLimitedException;
import java.time.Clock;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

class RateLimiterTest {

  private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
  private final Clock clock = mock(Clock.class);

  private RateLimiter limiter(boolean enabled) {
    PulseNetProperties properties = mock(PulseNetProperties.class);
    when(properties.rateLimit())
        .thenReturn(new PulseNetProperties.RateLimit(enabled, 3, 3, 3, Duration.ofMinutes(1)));
    return new RateLimiter(redis, properties, clock);
  }

  @Test
  void blocksAboveTheLimitReportedByRedis() {
    when(redis.execute(any(RedisScript.class), anyList(), any())).thenReturn(3L, 4L);
    RateLimiter limiter = limiter(true);
    assertThatCode(() -> limiter.check("login", "ip", 3)).doesNotThrowAnyException();
    assertThatThrownBy(() -> limiter.check("login", "ip", 3))
        .isInstanceOf(RateLimitedException.class);
  }

  @Test
  void keepsProtectingWithoutRedisAndForgetsAfterTheWindow() {
    when(redis.execute(any(RedisScript.class), anyList(), any()))
        .thenThrow(new RedisConnectionFailureException("down"));
    when(clock.millis()).thenReturn(0L);
    RateLimiter limiter = limiter(true);
    limiter.check("login", "ip", 2);
    limiter.check("login", "ip", 2);
    assertThatThrownBy(() -> limiter.check("login", "ip", 2))
        .isInstanceOf(RateLimitedException.class);
    assertThatCode(() -> limiter.check("login", "other-ip", 2)).doesNotThrowAnyException();
    when(clock.millis()).thenReturn(60_000L);
    assertThatCode(() -> limiter.check("login", "ip", 2)).doesNotThrowAnyException();
  }

  @Test
  void canBeSwitchedOff() {
    limiter(false).check("login", "ip", 0);
    verifyNoInteractions(redis);
  }
}
