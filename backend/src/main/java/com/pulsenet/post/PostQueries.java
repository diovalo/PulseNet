package com.pulsenet.post;

import com.pulsenet.common.sql.Sql;
import com.pulsenet.media.MediaUrls;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Read model for posts.
 *
 * <p>A page of any size is hydrated with a constant number of statements: posts with authors
 * (quoted posts included), media, and the viewer's state.
 */
@Repository
public class PostQueries {

  private final JdbcClient jdbc;

  public PostQueries(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /** Two statements regardless of the number of ids. Unknown ids are simply absent. */
  public Map<Long, PostCore> loadCores(Collection<Long> ids) {
    if (ids.isEmpty()) {
      return Map.of();
    }
    Map<Long, PostCore> rows = new LinkedHashMap<>();
    jdbc.sql(
            """
            SELECT p.id, p.content, p.parent_id, p.root_id, p.quote_of_id, p.like_count,
                   p.reply_count, p.repost_count, p.quote_count, p.created_at, p.edited_at,
                   p.deleted_at, u.id AS author_id, u.username, u.status, pr.display_name,
                   pr.avatar_media_id, pu.username AS reply_to
            FROM posts p
            JOIN users u ON u.id = p.author_id
            JOIN profiles pr ON pr.user_id = u.id
            LEFT JOIN posts parent ON parent.id = p.parent_id
            LEFT JOIN users pu ON pu.id = parent.author_id
            WHERE p.id IN (
              SELECT id FROM posts WHERE id = ANY (:ids)
              UNION
              SELECT quote_of_id FROM posts WHERE id = ANY (:ids))
            """)
        .param("ids", array(ids))
        .query(PostQueries::mapCore)
        .list()
        .forEach(core -> rows.put(core.id(), core));

    Map<Long, List<PostCore.Media>> media = loadMedia(rows.keySet());
    Map<Long, PostCore> result = new HashMap<>();
    for (Long id : ids) {
      PostCore core = rows.get(id);
      if (core == null) {
        continue;
      }
      PostCore quote = core.quoteOfId() == null ? null : rows.get(core.quoteOfId());
      if (quote != null) {
        quote = quote.with(media.getOrDefault(quote.id(), List.of()), null);
      }
      result.put(id, core.with(media.getOrDefault(id, List.of()), quote));
    }
    return result;
  }

  private Map<Long, List<PostCore.Media>> loadMedia(Set<Long> postIds) {
    Map<Long, List<PostCore.Media>> media = new HashMap<>();
    if (postIds.isEmpty()) {
      return media;
    }
    RowCallbackHandler collect =
        rs ->
            media
                .computeIfAbsent(rs.getLong("post_id"), k -> new ArrayList<>())
                .add(
                    new PostCore.Media(
                        MediaUrls.of(rs.getObject("id", UUID.class)),
                        rs.getString("alt_text"),
                        rs.getInt("width"),
                        rs.getInt("height")));
    jdbc.sql(
            """
            SELECT pm.post_id, pm.alt_text, m.id, m.width, m.height
            FROM post_media pm JOIN media m ON m.id = pm.media_id
            WHERE pm.post_id = ANY (:ids) ORDER BY pm.post_id, pm.position
            """)
        .param("ids", array(postIds))
        .query(collect);
    return media;
  }

  /** One statement for all viewer-specific flags of a page. */
  ViewerState loadViewerState(Long viewerId, Collection<PostCore> cores) {
    if (viewerId == null || cores.isEmpty()) {
      return ViewerState.ANONYMOUS;
    }
    Set<Long> postIds = new HashSet<>();
    Set<Long> authorIds = new HashSet<>();
    for (PostCore core : cores) {
      postIds.add(core.id());
      authorIds.add(core.author().id());
      if (core.quote() != null) {
        authorIds.add(core.quote().author().id());
      }
    }
    Map<String, Set<Long>> found = new HashMap<>();
    RowCallbackHandler collect =
        rs ->
            found.computeIfAbsent(rs.getString("kind"), k -> new HashSet<>()).add(rs.getLong("id"));
    jdbc.sql(
            """
            SELECT 'L' AS kind, post_id AS id FROM likes WHERE user_id = :viewer AND post_id = ANY (:posts)
            UNION ALL
            SELECT 'R', post_id FROM reposts WHERE user_id = :viewer AND post_id = ANY (:posts)
            UNION ALL
            SELECT 'B', post_id FROM bookmarks WHERE user_id = :viewer AND post_id = ANY (:posts)
            UNION ALL
            SELECT 'H', blocked_id FROM blocks WHERE blocker_id = :viewer AND blocked_id = ANY (:authors)
            UNION ALL
            SELECT 'H', blocker_id FROM blocks WHERE blocked_id = :viewer AND blocker_id = ANY (:authors)
            """)
        .param("viewer", viewerId)
        .param("posts", array(postIds))
        .param("authors", array(authorIds))
        .query(collect);
    return new ViewerState(
        found.getOrDefault("L", Set.of()),
        found.getOrDefault("R", Set.of()),
        found.getOrDefault("B", Set.of()),
        found.getOrDefault("H", Set.of()));
  }

  /** The post, if it exists and the viewer may see it. */
  public Optional<PostRef> findVisible(long postId, Long viewerId) {
    return jdbc.sql(
            """
            SELECT p.id, p.author_id, u.username AS author_username, p.parent_id, p.root_id,
                   p.quote_of_id
            FROM posts p JOIN users u ON u.id = p.author_id AND u.status = 'ACTIVE'
            WHERE p.id = :id AND p.deleted_at IS NULL
            """
                + Sql.NOT_BLOCKED)
        .param("id", postId)
        .param("viewer", Sql.viewer(viewerId))
        .query(PostRef.class)
        .optional();
  }

  /** Keeps the ids the viewer may see, in their original order. */
  public List<Long> filterVisible(List<Long> ids, Long viewerId) {
    if (ids.isEmpty()) {
      return List.of();
    }
    Set<Long> visible =
        jdbc.sql(
                """
                SELECT p.id FROM posts p JOIN users u ON u.id = p.author_id AND u.status = 'ACTIVE'
                WHERE p.id = ANY (:ids) AND p.deleted_at IS NULL
                """
                    + Sql.NOT_BLOCKED)
            .param("ids", array(ids))
            .param("viewer", Sql.viewer(viewerId))
            .query(Long.class)
            .set();
    return ids.stream().filter(visible::contains).toList();
  }

  /**
   * Direct replies in chronological order. A deleted reply stays as a tombstone while it still has
   * answers, so the conversation below it remains reachable.
   */
  public List<Long> replyIds(long parentId, Long viewerId, long after, int limit) {
    return jdbc.sql(
            """
            SELECT p.id FROM posts p JOIN users u ON u.id = p.author_id AND u.status = 'ACTIVE'
            WHERE p.parent_id = :parent AND p.id > :after
              AND (p.deleted_at IS NULL OR p.reply_count > 0)
            """
                + Sql.NOT_BLOCKED
                + " ORDER BY p.id LIMIT :limit")
        .param("parent", parentId)
        .param("viewer", Sql.viewer(viewerId))
        .param("after", after)
        .param("limit", limit)
        .query(Long.class)
        .list();
  }

  /** Ancestors of a reply from the conversation root downwards. */
  public List<Long> ancestorIds(long postId, int maxDepth) {
    return jdbc.sql(
            """
            WITH RECURSIVE up AS (
              SELECT parent_id AS id, 1 AS depth FROM posts WHERE id = :id
              UNION ALL
              SELECT p.parent_id, up.depth + 1 FROM posts p JOIN up ON p.id = up.id
              WHERE up.depth < :max
            )
            SELECT id FROM up WHERE id IS NOT NULL ORDER BY depth DESC
            """)
        .param("id", postId)
        .param("max", maxDepth)
        .query(Long.class)
        .list();
  }

  /**
   * Ids are bound as one array. An expanded IN list would be a different statement for every page
   * size, which defeats PostgreSQL's prepared plans.
   */
  private static Long[] array(Collection<Long> ids) {
    return ids.toArray(Long[]::new);
  }

  private static PostCore mapCore(ResultSet rs, int row) throws SQLException {
    OffsetDateTime editedAt = rs.getObject("edited_at", OffsetDateTime.class);
    boolean hidden = rs.getObject("deleted_at") != null || !"ACTIVE".equals(rs.getString("status"));
    return new PostCore(
        rs.getLong("id"),
        new PostCore.Author(
            rs.getLong("author_id"),
            rs.getString("username"),
            rs.getString("display_name"),
            MediaUrls.of(rs.getObject("avatar_media_id", UUID.class))),
        rs.getString("content"),
        rs.getObject("parent_id", Long.class),
        rs.getObject("root_id", Long.class),
        rs.getString("reply_to"),
        rs.getObject("quote_of_id", Long.class),
        null,
        List.of(),
        rs.getInt("like_count"),
        rs.getInt("reply_count"),
        rs.getInt("repost_count"),
        rs.getInt("quote_count"),
        rs.getObject("created_at", OffsetDateTime.class).toInstant(),
        editedAt == null ? null : editedAt.toInstant(),
        hidden);
  }
}
