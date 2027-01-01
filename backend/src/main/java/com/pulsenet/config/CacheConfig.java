package com.pulsenet.config;

import com.pulsenet.common.cache.CacheNames;
import com.pulsenet.common.cache.LoggingCacheErrorHandler;
import com.pulsenet.post.PostCore;
import com.pulsenet.post.TrendingSnapshot;
import com.pulsenet.profile.PublicProfile;
import com.pulsenet.search.TrendingTags;
import com.pulsenet.user.AccountStatus;
import io.lettuce.core.ClientOptions;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.data.redis.autoconfigure.LettuceClientOptionsBuilderCustomizer;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.cache.support.NoOpCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.cache.RedisCacheWriter;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;
import tools.jackson.databind.json.JsonMapper;

/**
 * Redis as a non-critical cache-aside layer.
 *
 * <p>Every cache holds exactly one viewer-independent value type and is (de)serialised with a typed
 * serializer, so no class names are stored in Redis and no private data can leak between users.
 */
@Configuration
@EnableCaching
public class CacheConfig implements CachingConfigurer {

  private static final Logger log = LoggerFactory.getLogger(CacheConfig.class);
  private static final String KEY_PREFIX = "pulsenet:v1:";

  private static final Map<String, Class<?>> CACHES = new LinkedHashMap<>();

  static {
    CACHES.put(CacheNames.PROFILES, PublicProfile.class);
    CACHES.put(CacheNames.POSTS, PostCore.class);
    CACHES.put(CacheNames.TRENDING_POSTS, TrendingSnapshot.class);
    CACHES.put(CacheNames.TRENDING_HASHTAGS, TrendingTags.class);
    CACHES.put(CacheNames.ACCOUNT_STATUS, AccountStatus.class);
  }

  @Bean
  CacheManager cacheManager(
      PulseNetProperties properties, RedisConnectionFactory connectionFactory, JsonMapper mapper) {
    PulseNetProperties.Cache settings = properties.cache();
    if (!settings.enabled()) {
      log.warn("Caching is disabled; every read goes to PostgreSQL");
      return new NoOpCacheManager();
    }
    Map<String, RedisCacheConfiguration> configurations = new LinkedHashMap<>();
    CACHES.forEach((name, type) -> {
      Duration ttl = settings.ttl().getOrDefault(name, settings.defaultTtl());
      configurations.put(name, configuration(type, ttl, mapper));
    });
    // By default the writer sends puts and evictions asynchronously, over another connection than
    // reads. A late put could then overtake an eviction and bring a stale value back.
    RedisCacheWriter writer =
        RedisCacheWriter.create(connectionFactory, config -> config.immediateWrites());
    return RedisCacheManager.builder(writer)
        .withInitialCacheConfigurations(configurations)
        .disableCreateOnMissingCache()
        .enableStatistics()
        .build();
  }

  private static <T> RedisCacheConfiguration configuration(
      Class<T> type, Duration ttl, JsonMapper mapper) {
    return RedisCacheConfiguration.defaultCacheConfig()
        .computePrefixWith(cache -> KEY_PREFIX + cache + ":")
        .entryTtl(ttl)
        .disableCachingNullValues()
        .serializeValuesWith(
            SerializationPair.fromSerializer(new JacksonJsonRedisSerializer<>(mapper, type)));
  }

  /** Fail fast while Redis is down instead of queueing commands until the timeout. */
  @Bean
  LettuceClientOptionsBuilderCustomizer failFastRedis() {
    return options ->
        options.disconnectedBehavior(ClientOptions.DisconnectedBehavior.REJECT_COMMANDS);
  }

  @Override
  public CacheErrorHandler errorHandler() {
    return new LoggingCacheErrorHandler();
  }
}
