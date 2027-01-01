-- The following feed only needs (id, post_id) of the newest reposts per account. With post_id in
-- the index, PostgreSQL answers that from the index alone (docs/performance/QUERY_PLANS.md).
DROP INDEX ix_reposts_user_timeline;
CREATE INDEX ix_reposts_user_timeline ON reposts (user_id, id DESC) INCLUDE (post_id);
