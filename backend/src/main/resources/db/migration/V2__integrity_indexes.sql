-- Indexes that carry business rules or support foreign keys and basic lookups.

-- Repeating like -> unlike -> like must not notify the author again.
CREATE UNIQUE INDEX ux_notifications_once
    ON notifications (recipient_id, actor_id, type, COALESCE(post_id, 0))
    WHERE type IN ('FOLLOW', 'LIKE', 'REPOST');

-- One open report per reporter and target.
CREATE UNIQUE INDEX ux_reports_open
    ON reports (reporter_id, reported_user_id, COALESCE(post_id, 0))
    WHERE status = 'OPEN';

CREATE INDEX ix_refresh_sessions_user   ON refresh_sessions (user_id) WHERE revoked_at IS NULL;
CREATE INDEX ix_refresh_sessions_family ON refresh_sessions (family_id);
CREATE INDEX ix_blocks_blocked          ON blocks (blocked_id, blocker_id);
CREATE INDEX ix_likes_post              ON likes (post_id);
CREATE INDEX ix_reposts_post            ON reposts (post_id);
CREATE INDEX ix_bookmarks_post          ON bookmarks (post_id);
CREATE INDEX ix_mentions_user           ON mentions (user_id);
CREATE INDEX ix_media_owner             ON media (owner_id);
CREATE INDEX ix_notifications_post      ON notifications (post_id) WHERE post_id IS NOT NULL;
CREATE INDEX ix_reports_queue           ON reports (status, id DESC);
CREATE INDEX ix_reports_post            ON reports (post_id) WHERE post_id IS NOT NULL;
