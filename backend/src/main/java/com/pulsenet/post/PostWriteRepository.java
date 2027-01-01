package com.pulsenet.post;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Set-based writes around a post: tags, mentions, media, counters and removal. */
@Repository
public class PostWriteRepository {

  private final JdbcClient jdbc;
  private final JdbcTemplate template;

  public PostWriteRepository(JdbcClient jdbc, JdbcTemplate template) {
    this.jdbc = jdbc;
    this.template = template;
  }

  public void replaceHashtags(long postId, Set<String> tags) {
    jdbc.sql("DELETE FROM post_hashtags WHERE post_id = ?").param(postId).update();
    if (tags.isEmpty()) {
      return;
    }
    // Sorted, so that concurrent posts with overlapping new tags take locks in the same order.
    List<String> sorted = tags.stream().sorted().toList();
    template.batchUpdate(
        "INSERT INTO hashtags (tag) VALUES (?) ON CONFLICT (tag) DO NOTHING",
        sorted.stream().map(tag -> new Object[] {tag}).toList());
    jdbc.sql(
            """
            INSERT INTO post_hashtags (post_id, hashtag_id)
            SELECT :post, id FROM hashtags WHERE tag IN (:tags)
            """)
        .param("post", postId)
        .param("tags", sorted)
        .update();
  }

  /** Stores mentions of existing users and returns only those that are new for this post. */
  public Set<Long> replaceMentions(long postId, Set<String> usernames) {
    if (usernames.isEmpty()) {
      jdbc.sql("DELETE FROM mentions WHERE post_id = ?").param(postId).update();
      return Set.of();
    }
    jdbc.sql(
            """
            DELETE FROM mentions m USING users u
            WHERE m.post_id = :post AND u.id = m.user_id AND u.username NOT IN (:names)
            """)
        .param("post", postId)
        .param("names", usernames)
        .update();
    return new HashSet<>(
        jdbc.sql(
                """
                INSERT INTO mentions (post_id, user_id)
                SELECT :post, id FROM users WHERE username IN (:names) AND status = 'ACTIVE'
                ON CONFLICT DO NOTHING RETURNING user_id
                """)
            .param("post", postId)
            .param("names", usernames)
            .query(Long.class)
            .list());
  }

  public void attachMedia(long postId, List<PostDtos.Attachment> attachments) {
    for (int position = 0; position < attachments.size(); position++) {
      PostDtos.Attachment attachment = attachments.get(position);
      jdbc.sql("INSERT INTO post_media (post_id, media_id, position, alt_text) VALUES (?, ?, ?, ?)")
          .params(postId, attachment.mediaId(), position, attachment.altText())
          .update();
    }
  }

  /** Atomic increment; the row lock taken by UPDATE makes lost updates impossible. */
  public void adjustReplyCount(long postId, int delta) {
    jdbc.sql("UPDATE posts SET reply_count = reply_count + ? WHERE id = ?")
        .params(delta, postId)
        .update();
  }

  public void adjustQuoteCount(long postId, int delta) {
    jdbc.sql("UPDATE posts SET quote_count = quote_count + ? WHERE id = ?")
        .params(delta, postId)
        .update();
  }

  public void adjustAuthorPostCount(long userId, int delta) {
    jdbc.sql("UPDATE profiles SET post_count = post_count + ? WHERE user_id = ?")
        .params(delta, userId)
        .update();
  }

  /** False when the post was already deleted, so counters are adjusted exactly once. */
  public boolean markDeleted(long postId) {
    return jdbc.sql(
                """
                UPDATE posts SET deleted_at = now(), version = version + 1
                WHERE id = ? AND deleted_at IS NULL
                """)
            .param(postId)
            .update()
        == 1;
  }

  /** Removes everything that would still surface a deleted post. */
  public void detach(long postId) {
    for (String table : List.of("post_hashtags", "mentions", "reposts", "notifications")) {
      jdbc.sql("DELETE FROM " + table + " WHERE post_id = ?").param(postId).update();
    }
  }

  public List<Long> quotingPosts(long postId, int limit) {
    return jdbc.sql("SELECT id FROM posts WHERE quote_of_id = ? ORDER BY id DESC LIMIT ?")
        .params(postId, limit)
        .query(Long.class)
        .list();
  }
}
