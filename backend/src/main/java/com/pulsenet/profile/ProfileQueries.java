package com.pulsenet.profile;

import com.pulsenet.media.MediaUrls;
import com.pulsenet.profile.ProfileDtos.Relationship;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Read model for profiles: one statement per question instead of an entity graph. */
@Repository
public class ProfileQueries {

  private final JdbcClient jdbc;

  public ProfileQueries(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  public Optional<PublicProfile> findPublic(String username) {
    return jdbc.sql(
            """
            SELECT u.id, u.username, u.created_at, p.display_name, p.bio, p.location, p.website,
                   p.avatar_media_id, p.cover_media_id,
                   p.follower_count, p.following_count, p.post_count
            FROM users u JOIN profiles p ON p.user_id = u.id
            WHERE u.username = :username AND u.status = 'ACTIVE'
            """)
        .param("username", username)
        .query(ProfileQueries::mapPublic)
        .optional();
  }

  /** Empty when the profile owner has blocked the viewer. */
  public Optional<Relationship> findRelationship(long viewerId, long userId) {
    return jdbc.sql(
            """
            SELECT EXISTS (SELECT 1 FROM follows WHERE follower_id = :viewer AND followee_id = :user) AS following,
                   EXISTS (SELECT 1 FROM follows WHERE follower_id = :user AND followee_id = :viewer) AS follows_you,
                   EXISTS (SELECT 1 FROM blocks WHERE blocker_id = :viewer AND blocked_id = :user) AS blocked,
                   EXISTS (SELECT 1 FROM blocks WHERE blocker_id = :user AND blocked_id = :viewer) AS blocked_by
            """)
        .param("viewer", viewerId)
        .param("user", userId)
        .query((rs, i) ->
            rs.getBoolean("blocked_by")
                ? Optional.<Relationship>empty()
                : Optional.of(
                    new Relationship(
                        false,
                        rs.getBoolean("following"),
                        rs.getBoolean("follows_you"),
                        rs.getBoolean("blocked"))))
        .single();
  }

  private static PublicProfile mapPublic(ResultSet rs, int row) throws SQLException {
    return new PublicProfile(
        rs.getLong("id"),
        rs.getString("username"),
        rs.getString("display_name"),
        rs.getString("bio"),
        rs.getString("location"),
        rs.getString("website"),
        MediaUrls.of(rs.getObject("avatar_media_id", UUID.class)),
        MediaUrls.of(rs.getObject("cover_media_id", UUID.class)),
        rs.getInt("follower_count"),
        rs.getInt("following_count"),
        rs.getInt("post_count"),
        rs.getObject("created_at", OffsetDateTime.class).toInstant());
  }

  /** Maps the columns produced by {@link com.pulsenet.common.sql.Sql#USER_SUMMARY}. */
  public static UserSummary mapSummary(ResultSet rs, int row) throws SQLException {
    return new UserSummary(
        rs.getLong("id"),
        rs.getString("username"),
        rs.getString("display_name"),
        MediaUrls.of(rs.getObject("avatar_media_id", UUID.class)),
        rs.getString("bio"),
        rs.getBoolean("following"),
        rs.getBoolean("is_me"));
  }
}
