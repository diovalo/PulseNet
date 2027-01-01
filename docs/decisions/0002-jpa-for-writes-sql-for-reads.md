# 2. JPA for writes, SQL for reads

**Status:** accepted

**Context.** Hibernate handles aggregates with validation, optimistic locking and life cycles well. Feeds, search and relationship tables need set-based SQL: `LATERAL`, `ON CONFLICT`, full-text search.

**Decision.** Entities for users, profiles, posts, sessions, media, reports. `JdbcClient` for read models and for pure relation tables such as likes and follows. Both share the connection of the current transaction.

**Consequences.** Every hot query is visible in the code and can be pasted into `EXPLAIN`. N+1 queries cannot arise from lazy loading, because responses are never built from entities. The price: SQL strings are checked by integration tests only, not by the compiler, and an entity has to be flushed before SQL can see it (`saveAndFlush`).
