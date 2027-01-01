package com.pulsenet.feed;

import com.pulsenet.common.sql.Sql;
import com.pulsenet.media.MediaUrls;
import com.pulsenet.post.PostCore;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Fan-out-on-read feeds. All of them page by id, newest first. */
@Repository
public class FeedRepository {

  /** Reposts by one account, newest first. {@code %s} is the account's id. */
  private static final String REPOSTS_OF =
      """
      SELECT id AS cursor, post_id, user_id AS reposter
      FROM reposts
      WHERE user_id = %s AND id < :cursor
      ORDER BY id DESC LIMIT :limit
      """;

  /** Top-level posts by one account, newest first. */
  private static final String POSTS_OF =
      """
      SELECT id AS cursor, id AS post_id, NULL::bigint AS reposter
      FROM posts
      WHERE author_id = %s AND parent_id IS NULL AND deleted_at IS NULL AND id < :cursor
      ORDER BY id DESC LIMIT :limit
      """;

  /**
   * Cuts the merged ids to one page first; everything else is looked up for those few rows only.
   *
   * <p>A repost can point to a post that is hidden from the viewer. Such rows are flagged instead
   * of filtered, because the cursor must still advance past them. A page can therefore be shorter
   * than requested, but never skips anything.
   */
  private static final String MERGED =
      """
      SELECT entry.cursor, entry.post_id, ru.id AS reposter_id, ru.username, rp.display_name,
             rp.avatar_media_id,
             EXISTS (SELECT 1 FROM posts p JOIN users a ON a.id = p.author_id
                     WHERE p.id = entry.post_id AND p.deleted_at IS NULL AND a.status = 'ACTIVE'
      """
          + Sql.NOT_BLOCKED
          + """
          ) AS visible
          FROM (SELECT * FROM (%s) merged ORDER BY merged.cursor DESC LIMIT :limit) entry
          LEFT JOIN users ru ON ru.id = entry.reposter
          LEFT JOIN profiles rp ON rp.user_id = entry.reposter
          ORDER BY entry.cursor DESC
          """;

  /**
   * Following feed.
   *
   * <p>For each followed account the LATERAL subqueries read at most {@code :limit} entries from an
   * (author, id DESC) index and stop; the outer query merges those short lists. The cost therefore
   * depends on the number of followed accounts, not on how much they have ever posted.
   */
  static final String FOLLOWING =
      """
      WITH source AS (
        SELECT id FROM users WHERE id = :viewer
        UNION ALL
        SELECT u.id FROM follows f JOIN users u ON u.id = f.followee_id AND u.status = 'ACTIVE'
        WHERE f.follower_id = :viewer
      )
      """
          + MERGED.formatted(
              "SELECT e.* FROM source s CROSS JOIN LATERAL ("
                  + POSTS_OF.formatted("s.id")
                  + ") e UNION ALL SELECT e.* FROM source s CROSS JOIN LATERAL ("
                  + REPOSTS_OF.formatted("s.id")
                  + ") e");

  private static final String AUTHOR =
      MERGED.formatted(
          "("
              + POSTS_OF.formatted(":author")
              + ") UNION ALL ("
              + REPOSTS_OF.formatted(":author")
              + ")");

  private final JdbcClient jdbc;

  public FeedRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  public List<FeedRow> following(long viewer, long cursor, int limit) {
    return jdbc.sql(FOLLOWING)
        .param("viewer", viewer)
        .param("cursor", cursor)
        .param("limit", limit)
        .query(FeedRepository::mapRow)
        .list();
  }

  /** Newest posts of everybody. */
  public List<FeedRow> latest(long viewer, long cursor, int limit) {
    return publicPosts("", viewer, cursor, limit);
  }

  /** Newest posts of accounts the viewer does not follow yet. */
  public List<FeedRow> discover(long viewer, long cursor, int limit) {
    return publicPosts(
        """
         AND p.author_id <> :viewer
         AND NOT EXISTS (SELECT 1 FROM follows f
                         WHERE f.follower_id = :viewer AND f.followee_id = p.author_id)
        """,
        viewer,
        cursor,
        limit);
  }

  private List<FeedRow> publicPosts(String filter, long viewer, long cursor, int limit) {
    return jdbc.sql(
            "SELECT p.id FROM posts p JOIN users u ON u.id = p.author_id AND u.status = 'ACTIVE'"
                + " WHERE p.parent_id IS NULL AND p.deleted_at IS NULL AND p.id < :cursor "
                + filter
                + Sql.NOT_BLOCKED
                + " ORDER BY p.id DESC LIMIT :limit")
        .param("viewer", viewer)
        .param("cursor", cursor)
        .param("limit", limit)
        .query((rs, i) -> FeedRow.post(rs.getLong(1)))
        .list();
  }

  /** Posts and reposts of one account, for the profile page. */
  public List<FeedRow> author(long authorId, long viewer, long cursor, int limit) {
    return jdbc.sql(AUTHOR)
        .param("author", authorId)
        .param("viewer", viewer)
        .param("cursor", cursor)
        .param("limit", limit)
        .query(FeedRepository::mapRow)
        .list();
  }

  public List<FeedRow> authorReplies(long authorId, long cursor, int limit) {
    return jdbc.sql(
            """
            SELECT id FROM posts
            WHERE author_id = :author AND parent_id IS NOT NULL AND deleted_at IS NULL
              AND id < :cursor
            ORDER BY id DESC LIMIT :limit
            """)
        .param("author", authorId)
        .param("cursor", cursor)
        .param("limit", limit)
        .query((rs, i) -> FeedRow.post(rs.getLong(1)))
        .list();
  }

  /**
   * Weighted engagement divided by age^1.5. Replies count most, because they cost most effort.
   *
   * <p>The casts matter: EXTRACT returns numeric, and exact decimal arithmetic made this query ten
   * times slower than floating point.
   */
  public List<Long> trending(Instant since, int limit) {
    return jdbc.sql(
            """
            SELECT p.id FROM posts p JOIN users u ON u.id = p.author_id AND u.status = 'ACTIVE'
            WHERE p.parent_id IS NULL AND p.deleted_at IS NULL AND p.created_at > :since
            ORDER BY (1 + p.like_count + 2 * (p.repost_count + p.quote_count) + 3 * p.reply_count)
                     / power(greatest(extract(epoch FROM now() - p.created_at)::float8, 0) / 3600 + 2,
                             1.5::float8) DESC, p.id DESC
            LIMIT :limit
            """)
        .param("since", OffsetDateTime.ofInstant(since, ZoneOffset.UTC))
        .param("limit", limit)
        .query(Long.class)
        .list();
  }

  private static FeedRow mapRow(ResultSet rs, int row) throws SQLException {
    Long reposterId = rs.getObject("reposter_id", Long.class);
    PostCore.Author reposter =
        reposterId == null
            ? null
            : new PostCore.Author(
                reposterId,
                rs.getString("username"),
                rs.getString("display_name"),
                MediaUrls.of(rs.getObject("avatar_media_id", UUID.class)));
    return new FeedRow(
        rs.getLong("cursor"), rs.getLong("post_id"), reposter, rs.getBoolean("visible"));
  }

  public record FeedRow(long cursor, long postId, PostCore.Author repostedBy, boolean visible) {
    static FeedRow post(long id) {
      return new FeedRow(id, id, null, true);
    }
  }
}
