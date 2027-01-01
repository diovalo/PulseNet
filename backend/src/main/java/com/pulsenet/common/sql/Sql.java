package com.pulsenet.common.sql;

/** Fragments shared by the read-model queries, so that visibility rules exist only once. */
public final class Sql {

  /** Bound as {@code :viewer} for anonymous requests; matches no row. */
  public static final long ANONYMOUS = -1L;

  /**
   * Hides content between two users when either has blocked the other. Expects alias {@code p} with
   * {@code author_id} and parameter {@code :viewer}. Two separate anti-joins keep each one an index
   * lookup; a single one with OR would not be.
   */
  public static final String NOT_BLOCKED =
      """
       AND NOT EXISTS (SELECT 1 FROM blocks b WHERE b.blocker_id = :viewer AND b.blocked_id = p.author_id)
       AND NOT EXISTS (SELECT 1 FROM blocks b WHERE b.blocker_id = p.author_id AND b.blocked_id = :viewer)
      """;

  /** Same rule for user lists; expects alias {@code u} for users. */
  public static final String USER_NOT_BLOCKED =
      """
       AND NOT EXISTS (SELECT 1 FROM blocks b WHERE b.blocker_id = :viewer AND b.blocked_id = u.id)
       AND NOT EXISTS (SELECT 1 FROM blocks b WHERE b.blocker_id = u.id AND b.blocked_id = :viewer)
      """;

  /**
   * Columns for {@code UserSummary}; expects aliases {@code u} (users) and {@code pr} (profiles).
   */
  public static final String USER_SUMMARY =
      """
      u.id, u.username, pr.display_name, pr.avatar_media_id, pr.bio,
      EXISTS (SELECT 1 FROM follows me WHERE me.follower_id = :viewer AND me.followee_id = u.id) AS following,
      u.id = :viewer AS is_me
      """;

  private Sql() {}

  public static long viewer(Long viewerId) {
    return viewerId == null ? ANONYMOUS : viewerId;
  }

  /** Escapes LIKE wildcards in user input (backslash is PostgreSQL's default escape). */
  public static String escapeLike(String input) {
    return input.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
  }
}
