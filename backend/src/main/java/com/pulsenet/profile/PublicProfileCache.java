package com.pulsenet.profile;

import com.pulsenet.common.cache.CacheNames;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;

/** Cache-aside access to public profiles. A separate bean, because self-calls bypass the proxy. */
@Component
public class PublicProfileCache {

  private final ProfileQueries queries;

  public PublicProfileCache(ProfileQueries queries) {
    this.queries = queries;
  }

  @Cacheable(cacheNames = CacheNames.PROFILES, key = "#username", unless = "#result == null")
  public PublicProfile find(String username) {
    return queries.findPublic(username).orElse(null);
  }
}
