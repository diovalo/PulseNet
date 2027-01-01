package com.pulsenet.search;

import com.pulsenet.common.sql.Sql;
import com.pulsenet.profile.ProfileQueries;
import com.pulsenet.profile.UserSummary;
import com.pulsenet.search.TrendingTags.TagCount;
import com.pulsenet.search.TrendingTags.TrendingTag;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class SearchRepository {

  private final JdbcClient jdbc;

  public SearchRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /**
   * Substring search on user name and display name, backed by trigram indexes. UNION instead of OR,
   * because the two columns live in different tables and OR would prevent index use.
   */
  public List<UserSummary> users(String term, long viewer, int offset, int limit) {
    String escaped = Sql.escapeLike(term);
    String sql =
        """
        WITH hit AS (
          SELECT id FROM users WHERE username LIKE :contains
          UNION
          SELECT user_id FROM profiles WHERE lower(display_name) LIKE :contains
        )
        SELECT %s
        FROM hit JOIN users u ON u.id = hit.id JOIN profiles pr ON pr.user_id = u.id
        WHERE u.status = 'ACTIVE' %s
        ORDER BY (u.username = :term) DESC,
                 (u.username LIKE :prefix OR lower(pr.display_name) LIKE :prefix) DESC,
                 pr.follower_count DESC, u.id
        OFFSET :offset LIMIT :limit
        """
            .formatted(Sql.USER_SUMMARY, Sql.USER_NOT_BLOCKED);
    return jdbc.sql(sql)
        .param("contains", "%" + escaped + "%")
        .param("prefix", escaped + "%")
        .param("term", term)
        .param("viewer", viewer)
        .param("offset", offset)
        .param("limit", limit)
        .query(ProfileQueries::mapSummary)
        .list();
  }

  /** Full-text search including replies, newest first. */
  public List<Long> posts(String query, long viewer, long cursor, int limit) {
    return jdbc.sql(
            """
            SELECT p.id FROM posts p JOIN users u ON u.id = p.author_id AND u.status = 'ACTIVE'
            WHERE p.search_vector @@ websearch_to_tsquery('simple', :query)
              AND p.deleted_at IS NULL AND p.id < :cursor
            """
                + Sql.NOT_BLOCKED
                + " ORDER BY p.id DESC LIMIT :limit")
        .param("query", query)
        .param("viewer", viewer)
        .param("cursor", cursor)
        .param("limit", limit)
        .query(Long.class)
        .list();
  }

  public List<TagCount> hashtags(String prefix, int offset, int limit) {
    return jdbc.sql(
            """
            SELECT h.tag, count(*) AS post_count
            FROM hashtags h JOIN post_hashtags ph ON ph.hashtag_id = h.id
            WHERE h.tag LIKE :prefix
            GROUP BY h.id ORDER BY (h.tag = :term) DESC, post_count DESC, h.tag
            OFFSET :offset LIMIT :limit
            """)
        .param("prefix", Sql.escapeLike(prefix) + "%")
        .param("term", prefix)
        .param("offset", offset)
        .param("limit", limit)
        .query(TagCount.class)
        .list();
  }

  public List<Long> postsByHashtag(String tag, long viewer, long cursor, int limit) {
    return jdbc.sql(
            """
            SELECT p.id
            FROM post_hashtags ph
            JOIN posts p ON p.id = ph.post_id AND p.deleted_at IS NULL
            JOIN users u ON u.id = p.author_id AND u.status = 'ACTIVE'
            WHERE ph.hashtag_id = (SELECT id FROM hashtags WHERE tag = :tag)
              AND ph.post_id < :cursor
            """
                + Sql.NOT_BLOCKED
                + " ORDER BY ph.post_id DESC LIMIT :limit")
        .param("tag", tag)
        .param("viewer", viewer)
        .param("cursor", cursor)
        .param("limit", limit)
        .query(Long.class)
        .list();
  }

  /** Ranked by distinct authors, so that one busy account cannot push a tag. */
  public List<TrendingTag> trendingTags(Instant since, int limit) {
    return jdbc.sql(
            """
            SELECT h.tag, count(DISTINCT p.author_id) AS authors, count(*) AS post_count
            FROM posts p
            JOIN post_hashtags ph ON ph.post_id = p.id
            JOIN hashtags h ON h.id = ph.hashtag_id
            WHERE p.created_at > :since AND p.parent_id IS NULL AND p.deleted_at IS NULL
            GROUP BY h.id ORDER BY authors DESC, post_count DESC, h.tag LIMIT :limit
            """)
        .param("since", OffsetDateTime.ofInstant(since, ZoneOffset.UTC))
        .param("limit", limit)
        .query((rs, i) ->
            new TrendingTag(rs.getString("tag"), rs.getLong("post_count"), rs.getLong("authors")))
        .list();
  }

  public void remember(long userId, String query) {
    jdbc.sql(
            """
            INSERT INTO recent_searches (user_id, query, searched_at) VALUES (?, ?, clock_timestamp())
            ON CONFLICT (user_id, query) DO UPDATE SET searched_at = clock_timestamp()
            """)
        .params(userId, query)
        .update();
  }

  /** Keeps only the newest entries, so the table cannot grow without bound. */
  public void trimRecent(long userId, int keep) {
    jdbc.sql(
            """
            DELETE FROM recent_searches WHERE user_id = :user AND query NOT IN (
              SELECT query FROM recent_searches WHERE user_id = :user
              ORDER BY searched_at DESC LIMIT :keep)
            """)
        .param("user", userId)
        .param("keep", keep)
        .update();
  }

  public List<String> recent(long userId, int limit) {
    return jdbc.sql(
            "SELECT query FROM recent_searches WHERE user_id = ? ORDER BY searched_at DESC LIMIT ?")
        .params(userId, limit)
        .query(String.class)
        .list();
  }

  public void forget(long userId, String query) {
    jdbc.sql("DELETE FROM recent_searches WHERE user_id = ? AND query = ?")
        .params(userId, query)
        .update();
  }

  public void forgetAll(long userId) {
    jdbc.sql("DELETE FROM recent_searches WHERE user_id = ?").param(userId).update();
  }
}
