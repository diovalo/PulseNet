package com.pulsenet.notification;

import com.pulsenet.media.MediaUrls;
import com.pulsenet.post.PostCore;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class NotificationRepository {

  private static final String SELECT =
      """
      SELECT n.id, n.recipient_id, n.type, n.post_id, n.created_at, n.read_at,
             left(p.content, 140) AS excerpt,
             u.id AS actor_id, u.username, pr.display_name, pr.avatar_media_id
      FROM notifications n
      JOIN users u ON u.id = n.actor_id
      JOIN profiles pr ON pr.user_id = u.id
      LEFT JOIN posts p ON p.id = n.post_id
      """;

  private final JdbcClient jdbc;

  public NotificationRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /**
   * Creates notifications for all recipients who want them, in one statement. Skips the actor,
   * inactive accounts, switched-off types and blocked pairs. The partial unique index turns a
   * repeated like, follow or repost into a no-op.
   */
  public List<Long> create(
      NotificationType type, long actorId, Long postId, Collection<Long> recipientIds) {
    return jdbc.sql(
            """
            INSERT INTO notifications (recipient_id, actor_id, type, post_id)
            SELECT u.id, :actor, :type, :post
            FROM users u LEFT JOIN notification_preferences np ON np.user_id = u.id
            WHERE u.id IN (:recipients) AND u.id <> :actor AND u.status = 'ACTIVE'
              AND COALESCE(np.%s, TRUE)
              AND NOT EXISTS (SELECT 1 FROM blocks b WHERE b.blocker_id = u.id AND b.blocked_id = :actor)
              AND NOT EXISTS (SELECT 1 FROM blocks b WHERE b.blocker_id = :actor AND b.blocked_id = u.id)
            ON CONFLICT DO NOTHING RETURNING id
            """
                .formatted(type.preference()))
        .param("actor", actorId)
        .param("type", type.name())
        .param("post", postId, Types.BIGINT)
        .param("recipients", recipientIds)
        .query(Long.class)
        .list();
  }

  public List<Addressed> load(Collection<Long> ids) {
    return jdbc.sql(SELECT + " WHERE n.id IN (:ids)")
        .param("ids", ids)
        .query((rs, i) -> new Addressed(rs.getLong("recipient_id"), map(rs, i)))
        .list();
  }

  public List<NotificationResponse> page(long recipientId, long cursor, int limit) {
    return jdbc.sql(
            SELECT
                + " WHERE n.recipient_id = :recipient AND n.id < :cursor"
                + " ORDER BY n.id DESC LIMIT :limit")
        .param("recipient", recipientId)
        .param("cursor", cursor)
        .param("limit", limit)
        .query(NotificationRepository::map)
        .list();
  }

  public long countUnread(long recipientId) {
    return jdbc.sql("SELECT count(*) FROM notifications WHERE recipient_id = ? AND read_at IS NULL")
        .param(recipientId)
        .query(Long.class)
        .single();
  }

  /** The recipient is part of the condition, so nobody can touch another user's notification. */
  public boolean markRead(long recipientId, long id) {
    return jdbc.sql(
                """
                UPDATE notifications SET read_at = COALESCE(read_at, now())
                WHERE id = ? AND recipient_id = ?
                """)
            .params(id, recipientId)
            .update()
        == 1;
  }

  public void markAllRead(long recipientId) {
    jdbc.sql("UPDATE notifications SET read_at = now() WHERE recipient_id = ? AND read_at IS NULL")
        .param(recipientId)
        .update();
  }

  public void deleteBetween(long first, long second) {
    jdbc.sql(
            """
            DELETE FROM notifications
            WHERE (recipient_id = :a AND actor_id = :b) OR (recipient_id = :b AND actor_id = :a)
            """)
        .param("a", first)
        .param("b", second)
        .update();
  }

  private static NotificationResponse map(ResultSet rs, int row) throws SQLException {
    return new NotificationResponse(
        rs.getLong("id"),
        NotificationType.valueOf(rs.getString("type")),
        new PostCore.Author(
            rs.getLong("actor_id"),
            rs.getString("username"),
            rs.getString("display_name"),
            MediaUrls.of(rs.getObject("avatar_media_id", UUID.class))),
        rs.getObject("post_id", Long.class),
        rs.getString("excerpt"),
        rs.getObject("created_at", OffsetDateTime.class).toInstant(),
        rs.getObject("read_at") != null);
  }

  /** A notification together with the only user who may see it. */
  public record Addressed(long recipientId, NotificationResponse notification) {}
}
