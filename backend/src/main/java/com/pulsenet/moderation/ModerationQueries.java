package com.pulsenet.moderation;

import com.pulsenet.common.sql.Sql;
import com.pulsenet.moderation.ModerationDtos.AdminUserView;
import com.pulsenet.moderation.ModerationDtos.AuditView;
import com.pulsenet.moderation.ModerationDtos.ReportView;
import com.pulsenet.user.UserOrigin;
import com.pulsenet.user.UserStatus;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class ModerationQueries {

  private final JdbcClient jdbc;

  public ModerationQueries(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  public List<ReportView> reports(ReportStatus status, long cursor, int limit) {
    return jdbc.sql(
            """
            SELECT r.id, r.reason, r.details, r.status, r.created_at, r.reported_user_id, r.post_id,
                   r.resolved_at, reporter.username AS reporter, reported.username AS reported,
                   resolver.username AS resolver, p.content, p.deleted_at
            FROM reports r
            JOIN users reporter ON reporter.id = r.reporter_id
            JOIN users reported ON reported.id = r.reported_user_id
            LEFT JOIN users resolver ON resolver.id = r.resolved_by
            LEFT JOIN posts p ON p.id = r.post_id
            WHERE r.status = :status AND r.id < :cursor
            ORDER BY r.id DESC LIMIT :limit
            """)
        .param("status", status.name())
        .param("cursor", cursor)
        .param("limit", limit)
        .query((rs, i) ->
            new ReportView(
                rs.getLong("id"),
                ReportReason.valueOf(rs.getString("reason")),
                rs.getString("details"),
                ReportStatus.valueOf(rs.getString("status")),
                instant(rs, "created_at"),
                rs.getString("reporter"),
                rs.getLong("reported_user_id"),
                rs.getString("reported"),
                rs.getObject("post_id", Long.class),
                rs.getString("content"),
                rs.getObject("deleted_at") != null,
                rs.getString("resolver"),
                instant(rs, "resolved_at")))
        .list();
  }

  public List<AuditView> audit(long cursor, int limit) {
    return jdbc.sql(
            """
            SELECT a.id, a.action, a.target_post_id, a.report_id, a.note, a.created_at,
                   m.username AS moderator, t.username AS target
            FROM moderation_actions a
            JOIN users m ON m.id = a.moderator_id
            JOIN users t ON t.id = a.target_user_id
            WHERE a.id < :cursor ORDER BY a.id DESC LIMIT :limit
            """)
        .param("cursor", cursor)
        .param("limit", limit)
        .query((rs, i) ->
            new AuditView(
                rs.getLong("id"),
                ModerationActionType.valueOf(rs.getString("action")),
                rs.getString("moderator"),
                rs.getString("target"),
                rs.getObject("target_post_id", Long.class),
                rs.getObject("report_id", Long.class),
                rs.getString("note"),
                instant(rs, "created_at")))
        .list();
  }

  public List<AdminUserView> users(String term, UserStatus status, long cursor, int limit) {
    return jdbc.sql(
            """
            SELECT u.id, u.username, u.email, u.status, u.origin, u.created_at,
                   p.display_name, p.post_count, p.follower_count,
                   EXISTS (SELECT 1 FROM user_roles ur JOIN roles r ON r.id = ur.role_id
                           WHERE ur.user_id = u.id AND r.name = 'ADMIN') AS admin
            FROM users u JOIN profiles p ON p.user_id = u.id
            WHERE u.id < :cursor
              AND (:term = '' OR u.username LIKE :contains OR u.email LIKE :contains
                   OR lower(p.display_name) LIKE :contains)
              AND (:status = '' OR u.status = :status)
            ORDER BY u.id DESC LIMIT :limit
            """)
        .param("cursor", cursor)
        .param("term", term)
        .param("contains", "%" + Sql.escapeLike(term) + "%")
        .param("status", status == null ? "" : status.name())
        .param("limit", limit)
        .query((rs, i) ->
            new AdminUserView(
                rs.getLong("id"),
                rs.getString("username"),
                rs.getString("display_name"),
                rs.getString("email"),
                UserStatus.valueOf(rs.getString("status")),
                UserOrigin.valueOf(rs.getString("origin")),
                rs.getBoolean("admin"),
                rs.getInt("post_count"),
                rs.getInt("follower_count"),
                instant(rs, "created_at")))
        .list();
  }

  private static Instant instant(ResultSet rs, String column) throws SQLException {
    OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
    return value == null ? null : value.toInstant();
  }
}
