package com.pulsenet.post;

import com.pulsenet.common.cache.CacheNames;
import java.util.List;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;

/** Cache-aside access to single posts (detail pages). */
@Component
public class PostCoreCache {

  private final PostQueries queries;

  public PostCoreCache(PostQueries queries) {
    this.queries = queries;
  }

  @Cacheable(cacheNames = CacheNames.POSTS, key = "#postId", unless = "#result == null")
  public PostCore find(long postId) {
    PostCore core = queries.loadCores(List.of(postId)).get(postId);
    return core == null || core.deleted() ? null : core;
  }
}
