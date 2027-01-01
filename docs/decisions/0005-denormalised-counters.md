# 5. Counters next to the rows they count

**Status:** accepted

**Context.** Each post in a feed shows four counts. Counting rows for every page would dominate its cost.

**Decision.** `like_count` and the other counters are columns. They change by atomic increments in the same transaction, and only if the relation row was really inserted or deleted. Hibernate maps them read-only or not at all. Check constraints forbid negative values.

**Consequences.** Reads are cheap and counters are exact, which concurrency tests verify. Likes on one very popular post queue up on its row lock. If that became a bottleneck, increments could be collected and applied in batches, at the price of slightly delayed numbers.
