package com.pulsenet.post;

import com.pulsenet.common.cache.CacheInvalidator;
import com.pulsenet.common.cache.CacheNames;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Soft-deletes a post. Shared by authors and moderators, who are authorised by their callers. */
@Component
public class PostRemoval {

  private static final int MAX_QUOTES_TO_EVICT = 100;

  private final PostWriteRepository writes;
  private final CacheInvalidator invalidator;

  public PostRemoval(PostWriteRepository writes, CacheInvalidator invalidator) {
    this.writes = writes;
    this.invalidator = invalidator;
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public boolean remove(PostRef post) {
    if (!writes.markDeleted(post.id())) {
      return false;
    }
    writes.detach(post.id());
    if (post.parentId() != null) {
      writes.adjustReplyCount(post.parentId(), -1);
      invalidator.evict(CacheNames.POSTS, post.parentId());
    } else {
      writes.adjustAuthorPostCount(post.authorId(), -1);
      invalidator.evict(CacheNames.PROFILES, post.authorUsername());
    }
    if (post.quoteOfId() != null) {
      writes.adjustQuoteCount(post.quoteOfId(), -1);
      invalidator.evict(CacheNames.POSTS, post.quoteOfId());
    }
    invalidator.evict(CacheNames.POSTS, post.id());
    writes
        .quotingPosts(post.id(), MAX_QUOTES_TO_EVICT)
        .forEach(id -> invalidator.evict(CacheNames.POSTS, id));
    return true;
  }
}
