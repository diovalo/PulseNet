# 3. Fan-out on read

**Status:** accepted

**Context.** A home feed can be assembled when it is read or prepared when something is published.

**Decision.** Assemble on read with one `LATERAL` index scan per followed account.

**Consequences.** Publishing costs one insert, and blocks, suspensions and deletions apply immediately. Reading cost grows with the number of followed accounts. The comparison and the point at which to reconsider are described in [Architecture](../architecture/README.md#feed-strategy), measurements in [Query plans](../performance/QUERY_PLANS.md).
