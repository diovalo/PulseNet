# 1. Modular monolith

**Status:** accepted

**Context.** The product has many features that share data: a feed page touches posts, users, blocks, likes and media. One person develops it.

**Decision.** One application, one database, packages by business capability. Modules use each other's services, not each other's tables where a service exists. Read models may join across modules, because that is what a relational database is good at.

**Consequences.** Transactions cover a whole use case, for example like, counter and notification. There is one thing to build, test and deploy. The price: modules cannot be scaled or released separately, and only discipline and reviews protect the boundaries. The first candidates for a split would be media processing and live delivery, because their load differs from the rest.
