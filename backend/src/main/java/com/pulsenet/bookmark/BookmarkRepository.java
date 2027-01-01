package com.pulsenet.bookmark;

import com.pulsenet.common.sql.Sql;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class BookmarkRepository {

  private final JdbcClient jdbc;

  public BookmarkRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  public void add(long userId, long postId) {
    jdbc.sql("INSERT INTO bookmarks (user_id, post_id) VALUES (?, ?) ON CONFLICT DO NOTHING")
        .params(userId, postId)
        .update();
  }

  public void remove(long userId, long postId) {
    jdbc.sql("DELETE FROM bookmarks WHERE user_id = ? AND post_id = ?")
        .params(userId, postId)
        .update();
  }

  public List<Row> page(long userId, long cursor, int limit) {
    return jdbc.sql(
            """
            SELECT bm.id AS cursor, bm.post_id
            FROM bookmarks bm
            JOIN posts p ON p.id = bm.post_id AND p.deleted_at IS NULL
            JOIN users u ON u.id = p.author_id AND u.status = 'ACTIVE'
            WHERE bm.user_id = :viewer AND bm.id < :cursor
            """
                + Sql.NOT_BLOCKED
                + " ORDER BY bm.id DESC LIMIT :limit")
        .param("viewer", userId)
        .param("cursor", cursor)
        .param("limit", limit)
        .query(Row.class)
        .list();
  }

  public record Row(long cursor, long postId) {}
}
