package com.pulsenet.analytics;

import com.pulsenet.analytics.PlatformStats.DailyPosts;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.messaging.simp.user.SimpUserRegistry;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Figures for the admin dashboard, computed on demand. */
@Service
public class PlatformStatsService {

  private final JdbcClient jdbc;
  private final SimpUserRegistry connectedUsers;

  public PlatformStatsService(JdbcClient jdbc, SimpUserRegistry connectedUsers) {
    this.jdbc = jdbc;
    this.connectedUsers = connectedUsers;
  }

  @Transactional(readOnly = true)
  public PlatformStats current() {
    Map<String, Object> row =
        jdbc.sql(
                """
                SELECT u.registered, u.seeded, u.suspended, p.posts, p.replies,
                       (SELECT count(*) FROM likes) AS likes,
                       (SELECT count(*) FROM reposts) AS reposts,
                       (SELECT count(*) FROM follows) AS follows,
                       (SELECT count(*) FROM reports WHERE status = 'OPEN') AS open_reports
                FROM (SELECT count(*) FILTER (WHERE origin = 'REGISTERED') AS registered,
                             count(*) FILTER (WHERE origin = 'SEEDED') AS seeded,
                             count(*) FILTER (WHERE status = 'SUSPENDED') AS suspended
                      FROM users) u,
                     (SELECT count(*) FILTER (WHERE parent_id IS NULL) AS posts,
                             count(*) FILTER (WHERE parent_id IS NOT NULL) AS replies
                      FROM posts WHERE deleted_at IS NULL) p
                """)
            .query()
            .singleRow();
    List<DailyPosts> daily =
        jdbc.sql(
                """
                SELECT d::date AS day, count(p.id) AS posts
                FROM generate_series(current_date - 13, current_date, interval '1 day') d
                LEFT JOIN posts p ON p.created_at >= d AND p.created_at < d + interval '1 day'
                                 AND p.deleted_at IS NULL
                GROUP BY d ORDER BY d
                """)
            .query(DailyPosts.class)
            .list();
    return new PlatformStats(
        number(row, "registered"),
        number(row, "seeded"),
        number(row, "suspended"),
        number(row, "posts"),
        number(row, "replies"),
        number(row, "likes"),
        number(row, "reposts"),
        number(row, "follows"),
        number(row, "open_reports"),
        connectedUsers.getUserCount(),
        daily);
  }

  private static long number(Map<String, Object> row, String key) {
    return ((Number) row.get(key)).longValue();
  }
}
