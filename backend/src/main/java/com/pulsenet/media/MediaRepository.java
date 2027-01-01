package com.pulsenet.media;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface MediaRepository extends JpaRepository<Media, UUID> {

  @Query("select count(m) from Media m where m.ownerId = :ownerId and m.id in :ids")
  long countOwned(Long ownerId, Collection<UUID> ids);

  /** Uploads that were never attached to a post or profile. */
  @Query(
      nativeQuery = true,
      value =
          """
          SELECT m.* FROM media m
          WHERE m.created_at < :before
            AND NOT EXISTS (SELECT 1 FROM post_media pm WHERE pm.media_id = m.id)
            AND NOT EXISTS (SELECT 1 FROM profiles p
                            WHERE p.avatar_media_id = m.id OR p.cover_media_id = m.id)
          LIMIT 500
          """)
  List<Media> findOrphans(Instant before);
}
