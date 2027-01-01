# 7. Redis is optional at run time

**Status:** accepted

**Context.** Redis is used for caching, rate limits and announcements between instances.

**Decision.** None of these may make a request fail. Cache errors count as misses, eviction errors are logged and healed by the TTL, rate limits fall back to counters in the instance, live delivery falls back to local connections, and the subscription is retried in the background. While disconnected, commands are rejected at once instead of waiting.

**Consequences.** An outage costs speed, and with several instances live notifications may be missed until the next fetch. Redis runs without persistence and with `allkeys-lru`. This is only allowed because nothing in it is worth keeping. Consequently a flood of cache entries could evict rate limit counters; with real traffic these would deserve their own instance.
