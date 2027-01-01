package com.pulsenet.follow;

import com.pulsenet.common.sql.Sql;
import com.pulsenet.profile.ProfileQueries;
import com.pulsenet.profile.UserSummary;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Set-based access to the follow and block relations. */
@Repository
public class FollowRepository {

  private final JdbcClient jdbc;

  public FollowRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  public List<Member> findActive(long first, long second) {
    return jdbc.sql(
            "SELECT id, username FROM users WHERE id IN (:first, :second) AND status = 'ACTIVE'")
        .param("first", first)
        .param("second", second)
        .query(Member.class)
        .list();
  }

  /** Returns false when the relationship already existed. */
  public boolean insertFollow(long follower, long followee) {
    return jdbc.sql(
                "INSERT INTO follows (follower_id, followee_id) VALUES (?, ?) ON CONFLICT DO NOTHING")
            .params(follower, followee)
            .update()
        == 1;
  }

  public boolean deleteFollow(long follower, long followee) {
    return jdbc.sql("DELETE FROM follows WHERE follower_id = ? AND followee_id = ?")
            .params(follower, followee)
            .update()
        == 1;
  }

  /**
   * Adjusts both counters. The rows are always locked in ascending id order, so two users who
   * follow each other at the same moment cannot deadlock.
   */
  public void adjustCounts(long follower, long followee, int delta) {
    if (follower < followee) {
      adjust("following_count", follower, delta);
      adjust("follower_count", followee, delta);
    } else {
      adjust("follower_count", followee, delta);
      adjust("following_count", follower, delta);
    }
  }

  private void adjust(String column, long userId, int delta) {
    jdbc.sql("UPDATE profiles SET " + column + " = " + column + " + ? WHERE user_id = ?")
        .params(delta, userId)
        .update();
  }

  public boolean insertBlock(long blocker, long blocked) {
    return jdbc.sql(
                "INSERT INTO blocks (blocker_id, blocked_id) VALUES (?, ?) ON CONFLICT DO NOTHING")
            .params(blocker, blocked)
            .update()
        == 1;
  }

  public void deleteBlock(long blocker, long blocked) {
    jdbc.sql("DELETE FROM blocks WHERE blocker_id = ? AND blocked_id = ?")
        .params(blocker, blocked)
        .update();
  }

  public boolean blockExists(long first, long second) {
    return jdbc.sql(
            """
            SELECT EXISTS (SELECT 1 FROM blocks WHERE blocker_id = :a AND blocked_id = :b)
                OR EXISTS (SELECT 1 FROM blocks WHERE blocker_id = :b AND blocked_id = :a)
            """)
        .param("a", first)
        .param("b", second)
        .query(Boolean.class)
        .single();
  }

  public List<ListedUser> followers(long userId, long viewer, long cursor, int limit) {
    return list("f.followee_id = :user", "f.follower_id", userId, viewer, cursor, limit);
  }

  public List<ListedUser> following(long userId, long viewer, long cursor, int limit) {
    return list("f.follower_id = :user", "f.followee_id", userId, viewer, cursor, limit);
  }

  private List<ListedUser> list(
      String condition, String joinColumn, long userId, long viewer, long cursor, int limit) {
    String sql =
        "SELECT f.id AS cursor, "
            + Sql.USER_SUMMARY
            + " FROM follows f JOIN users u ON u.id = "
            + joinColumn
            + " JOIN profiles pr ON pr.user_id = u.id WHERE "
            + condition
            + " AND f.id < :cursor AND u.status = 'ACTIVE'"
            + Sql.USER_NOT_BLOCKED
            + " ORDER BY f.id DESC LIMIT :limit";
    return jdbc.sql(sql)
        .param("user", userId)
        .param("viewer", viewer)
        .param("cursor", cursor)
        .param("limit", limit)
        .query((rs, i) -> new ListedUser(rs.getLong("cursor"), ProfileQueries.mapSummary(rs, i)))
        .list();
  }

  public List<UserSummary> blockedBy(long userId, int limit) {
    return jdbc.sql(
            "SELECT "
                + Sql.USER_SUMMARY
                + """
                 FROM blocks bl JOIN users u ON u.id = bl.blocked_id
                 JOIN profiles pr ON pr.user_id = u.id
                 WHERE bl.blocker_id = :viewer
                 ORDER BY bl.created_at DESC LIMIT :limit
                """)
        .param("viewer", userId)
        .param("limit", limit)
        .query(ProfileQueries::mapSummary)
        .list();
  }

  /** Accounts followed by the people the user follows, topped up with popular accounts. */
  public List<UserSummary> suggestions(long userId, int limit) {
    return jdbc.sql(
            """
            WITH mine AS (
              SELECT followee_id AS id FROM follows WHERE follower_id = :viewer
            ), mutual AS (
              SELECT f.followee_id AS id, count(*) AS weight
              FROM mine m JOIN follows f ON f.follower_id = m.id
              GROUP BY f.followee_id ORDER BY weight DESC LIMIT 200
            ), popular AS (
              SELECT user_id AS id, 0::bigint AS weight FROM profiles
              ORDER BY follower_count DESC, user_id LIMIT 200
            ), candidates AS (
              SELECT id, max(weight) AS weight
              FROM (SELECT * FROM mutual UNION ALL SELECT * FROM popular) c
              WHERE id <> :viewer AND id NOT IN (SELECT id FROM mine)
              GROUP BY id
            )
            SELECT\s\
            """
                + Sql.USER_SUMMARY
                + " FROM candidates c JOIN users u ON u.id = c.id"
                + " JOIN profiles pr ON pr.user_id = u.id WHERE u.status = 'ACTIVE'"
                + Sql.USER_NOT_BLOCKED
                + " ORDER BY c.weight DESC, pr.follower_count DESC, u.id LIMIT :limit")
        .param("viewer", userId)
        .param("limit", limit)
        .query(ProfileQueries::mapSummary)
        .list();
  }

  public record Member(long id, String username) {}

  public record ListedUser(long cursor, UserSummary user) {}
}
