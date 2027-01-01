package com.pulsenet.interaction;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Likes and reposts. Every method reports whether a row really changed; the counter moves only
 * then, inside the same transaction.
 */
@Repository
public class InteractionRepository {

  private final JdbcClient jdbc;

  public InteractionRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  public boolean like(long userId, long postId) {
    return changed(
        "INSERT INTO likes (user_id, post_id) VALUES (?, ?) ON CONFLICT DO NOTHING",
        userId,
        postId);
  }

  public boolean unlike(long userId, long postId) {
    return changed("DELETE FROM likes WHERE user_id = ? AND post_id = ?", userId, postId);
  }

  public boolean repost(long userId, long postId) {
    return changed(
        "INSERT INTO reposts (user_id, post_id) VALUES (?, ?) ON CONFLICT DO NOTHING",
        userId,
        postId);
  }

  public boolean undoRepost(long userId, long postId) {
    return changed("DELETE FROM reposts WHERE user_id = ? AND post_id = ?", userId, postId);
  }

  public void adjustLikeCount(long postId, int delta) {
    jdbc.sql("UPDATE posts SET like_count = like_count + ? WHERE id = ?")
        .params(delta, postId)
        .update();
  }

  public void adjustRepostCount(long postId, int delta) {
    jdbc.sql("UPDATE posts SET repost_count = repost_count + ? WHERE id = ?")
        .params(delta, postId)
        .update();
  }

  public Engagement engagement(long userId, long postId) {
    return jdbc.sql(
            """
            SELECT p.id AS post_id, p.like_count, p.repost_count,
                   EXISTS (SELECT 1 FROM likes l WHERE l.user_id = :user AND l.post_id = p.id) AS liked,
                   EXISTS (SELECT 1 FROM reposts r WHERE r.user_id = :user AND r.post_id = p.id) AS reposted
            FROM posts p WHERE p.id = :post
            """)
        .param("user", userId)
        .param("post", postId)
        .query(Engagement.class)
        .single();
  }

  private boolean changed(String sql, long userId, long postId) {
    return jdbc.sql(sql).params(userId, postId).update() == 1;
  }

  /** Authoritative state after an interaction; clients replace their optimistic guess with it. */
  public record Engagement(
      long postId, int likeCount, int repostCount, boolean liked, boolean reposted) {}
}
