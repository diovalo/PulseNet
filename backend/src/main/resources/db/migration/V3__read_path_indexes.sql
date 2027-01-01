-- Read-path indexes. Kept in their own migration so that the benchmark can drop exactly
-- this set and measure the same queries before and after (docs/performance/QUERY_PLANS.md).

-- Following feed: newest top-level posts per followed author.
CREATE INDEX ix_posts_author_timeline ON posts (author_id, id DESC)
    WHERE parent_id IS NULL AND deleted_at IS NULL;
CREATE INDEX ix_reposts_user_timeline ON reposts (user_id, id DESC);

-- Profile "Replies" tab.
CREATE INDEX ix_posts_author_replies ON posts (author_id, id DESC)
    WHERE parent_id IS NOT NULL AND deleted_at IS NULL;

-- Latest and discover feeds.
CREATE INDEX ix_posts_latest ON posts (id DESC)
    WHERE parent_id IS NULL AND deleted_at IS NULL;

-- Trending scan is bounded by created_at.
CREATE INDEX ix_posts_recent ON posts (created_at DESC)
    WHERE parent_id IS NULL AND deleted_at IS NULL;

-- Threads and quote look-ups.
CREATE INDEX ix_posts_parent ON posts (parent_id, id) WHERE parent_id IS NOT NULL;
CREATE INDEX ix_posts_root   ON posts (root_id) WHERE root_id IS NOT NULL;
CREATE INDEX ix_posts_quote  ON posts (quote_of_id) WHERE quote_of_id IS NOT NULL;

-- Hashtag pages.
CREATE INDEX ix_post_hashtags_tag ON post_hashtags (hashtag_id, post_id DESC);
CREATE INDEX ix_hashtags_prefix   ON hashtags (tag text_pattern_ops);

-- Search.
CREATE INDEX ix_posts_search          ON posts USING GIN (search_vector);
CREATE INDEX ix_users_username_trgm   ON users USING GIN (username gin_trgm_ops);
CREATE INDEX ix_profiles_display_trgm ON profiles USING GIN (lower(display_name) gin_trgm_ops);

-- Follower / following lists, bookmarks, notifications, recent searches.
CREATE INDEX ix_follows_followee  ON follows (followee_id, id DESC);
CREATE INDEX ix_follows_follower  ON follows (follower_id, id DESC);
CREATE INDEX ix_bookmarks_user    ON bookmarks (user_id, id DESC);
CREATE INDEX ix_notifications_recipient ON notifications (recipient_id, id DESC);
CREATE INDEX ix_notifications_unread    ON notifications (recipient_id) WHERE read_at IS NULL;
CREATE INDEX ix_recent_searches_user    ON recent_searches (user_id, searched_at DESC);
