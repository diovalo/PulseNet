package com.pulsenet.post;

import java.time.Instant;
import java.util.List;

/**
 * The viewer-independent part of a post, as stored in the cache. Anything that depends on who is
 * looking (liked, bookmarked, blocked) is added by {@link PostReader}.
 */
public record PostCore(
    long id,
    Author author,
    String content,
    Long parentId,
    Long rootId,
    String replyToUsername,
    Long quoteOfId,
    PostCore quote,
    List<Media> media,
    int likeCount,
    int replyCount,
    int repostCount,
    int quoteCount,
    Instant createdAt,
    Instant editedAt,
    boolean deleted) {

  public record Author(long id, String username, String displayName, String avatarUrl) {}

  public record Media(String url, String altText, int width, int height) {}

  PostCore with(List<Media> media, PostCore quote) {
    return new PostCore(
        id,
        author,
        content,
        parentId,
        rootId,
        replyToUsername,
        quoteOfId,
        quote,
        media,
        likeCount,
        replyCount,
        repostCount,
        quoteCount,
        createdAt,
        editedAt,
        deleted);
  }
}
