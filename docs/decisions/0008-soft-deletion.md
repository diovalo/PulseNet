# 8. Soft deletion of posts

**Status:** accepted

**Context.** Deleting a post in the middle of a conversation would remove or orphan the replies of other people. Moderators need to see what was removed.

**Decision.** `deleted_at` hides the post. Tags, mentions, reposts and notifications are deleted. A deleted reply is shown as "not available" while it still has replies. Partial indexes exclude deleted posts.

**Consequences.** Every query has to respect `deleted_at`; the shared read model helps. The text remains in the database. A real service would need a retention period and a job that erases it finally; that is not implemented.
