# Architecture

PulseNet is a modular monolith: one deployable Spring Boot application whose packages follow business capabilities, one PostgreSQL database, and Redis as an optional accelerator.

```mermaid
flowchart LR
  browser["Browser<br/>React, TanStack Query"]
  subgraph docker["Docker network"]
    nginx["nginx<br/>static files, reverse proxy"]
    app["Spring Boot application"]
    pg[("PostgreSQL<br/>source of truth")]
    redis[("Redis<br/>cache, rate limits, pub/sub")]
    files[("Media volume")]
    prom["Prometheus"] --> graf["Grafana"]
  end
  browser -- "HTTPS / JSON" --> nginx
  browser <-- "WebSocket (STOMP)" --> nginx
  nginx --> app
  app --> pg
  app -. "may fail" .-> redis
  app --> files
  prom -- "management port 8081" --> app
```

Losing Redis makes the application slower, not unavailable. `RedisOutageIT` starts the whole application against a port where no Redis is listening and uses it.

## Modules

| Package | Responsibility |
| --- | --- |
| `auth` | Registration, login, refresh token rotation, sessions, password change, deactivation |
| `security` | Filter chain, JWT, rate limiter, access to the current user |
| `user` | Login identity, roles, account status |
| `profile` | Public profile, pictures |
| `follow` | Follow and block relations, suggestions |
| `post` | Posts, replies, quotes, hashtags, mentions, read model |
| `interaction` | Likes and reposts |
| `bookmark` | Private bookmarks |
| `feed` | Following, discover, latest and trending feeds, profile timelines |
| `search` | Users, posts, hashtags, trending topics, recent searches |
| `notification` | Persistent notifications, preferences; `push` delivers them live |
| `media` | Upload validation, re-encoding, storage |
| `moderation` | Reports, decisions, suspension, audit trail |
| `analytics` | Platform statistics for administrators |
| `seed` | Deterministic demo data |
| `common`, `config`, `exception` | Pagination, cache support, events, error format |

Inside a module: controller, service, repository, entity, and request/response records. Entities never leave the service layer.

Modules call each other through services. The one place where a direct call would create a cycle, "something happened, somebody should be notified", uses domain events (`DomainEvent`).

## A write request: liking a post

```mermaid
sequenceDiagram
  participant C as Client
  participant S as InteractionService
  participant DB as PostgreSQL
  participant N as NotificationListener
  participant R as Redis
  participant W as Recipient's browser
  C->>S: POST /posts/42/likes
  Note over S,DB: one transaction
  S->>DB: is the post visible for this user?
  S->>DB: INSERT INTO likes ... ON CONFLICT DO NOTHING
  alt a row was inserted
    S->>DB: UPDATE posts SET like_count = like_count + 1
    S->>N: PostLiked (synchronous)
    N->>DB: INSERT INTO notifications ... ON CONFLICT DO NOTHING
  end
  S->>DB: COMMIT
  S->>R: evict posts:42
  N->>R: PUBLISH notification
  R-->>N: every instance receives it
  N-->>W: STOMP message to the recipient only
  S-->>C: authoritative counts
```

- The primary key `(user_id, post_id)` decides whether something changed, not a previous `SELECT`. Repeated and simultaneous requests therefore count once.
- The counter changes by an atomic SQL increment. Hibernate does not even map it, so no stale entity can overwrite it.
- The notification row is part of the same transaction. The push happens after the commit and may fail; the client reads the stored row on its next connection.

## A read request: the following feed

1. `FeedRepository.following` returns ids only: per followed account, at most one page from an index, merged and cut.
2. `PostQueries` loads all posts of the page with authors and quoted posts, then all images: two statements for any page size.
3. One more statement fetches what the viewer liked, reposted, saved or must not see.

That is four statements per page, checked by `QueryCountIT`.

## Feed strategy

| | Fan-out on read (used here) | Fan-out on write |
| --- | --- | --- |
| Publishing | one insert | one insert per follower |
| Reading | merge of the followed accounts | one range scan of a prepared list |
| Storage | none | one row per post and follower |
| Follow, block, delete | effective immediately | the prepared lists must be repaired |
| Hard case | users who follow very many accounts | accounts with very many followers |

Fan-out on read fits: reads take about a millisecond in the database at the tested size, every rule (blocks, suspensions, deletions) applies at once, and there is no second copy to keep consistent. The point to change it would be when feed queries dominate the database. The usual answer then is a hybrid: prepared lists for most accounts, and accounts with very many followers merged in at read time.

## Cursor

Posts and reposts take their ids from one sequence. `ORDER BY id DESC` is therefore a total order over both, and a cursor is one number. Two consequences are accepted:

- Ids are assigned before the commit. A post whose transaction takes long can appear below newer ones; a reader who has already scrolled past sees it after a refresh.
- Trending and user search have no stable sort key. They page by offset within a capped list.

## Caching

| Cache | Content | TTL | Invalidated by |
| --- | --- | --- | --- |
| `profiles` | public part of a profile | 5 min | edits, follows, posts, status changes |
| `posts` | post without viewer-specific flags | 60 s | edits, likes, replies, reposts, deletion |
| `trending-posts` | ranking of 200 ids | 60 s | expiry only |
| `trending-hashtags` | top 20 | 2 min | expiry only |
| `account-status` | active, deactivated, suspended | 60 s | status changes |

Keys look like `pulsenet:v1:<cache>:<key>`; a changed value format gets a new version instead of a migration.

- **No private data.** Cached values are the same for everybody. What one viewer liked or blocked is added afterwards from the database.
- **Eviction after commit**, otherwise a concurrent reader could store the old row again. A tiny window remains between a reader's `SELECT` and its `SET`; the TTL limits it.
- **Synchronous writes.** The library sends cache writes asynchronously by default. A test caught an old value overtaking the eviction (`CacheIT.evictionIsNeverOvertakenByAnEarlierPut`), so immediate writes are switched on.
- An author's new name or picture can take up to 60 seconds to reach already cached posts.
- When a popular key expires, several requests may compute it at the same time. With a ranking that takes milliseconds this is harmless.

## Authentication

```mermaid
sequenceDiagram
  participant B as Browser
  participant A as API
  participant DB as PostgreSQL
  B->>A: POST /auth/login
  A->>DB: store SHA-256(refresh token), family F
  A-->>B: access token (JSON, 15 min) and refresh cookie (HttpOnly, SameSite=Strict)
  B->>A: requests with Authorization: Bearer
  Note over B: access token about to expire
  B->>A: POST /auth/refresh (cookie, custom header)
  A->>DB: mark old token as rotated, store new one in F
  A-->>B: new pair
  Note over B,A: a rotated token is used again after more than 10 s
  A->>DB: revoke all tokens of F
  A-->>B: 401, sign in again
```

- The access token stays in JavaScript memory, never in `localStorage`. The refresh token is invisible to scripts.
- Bearer requests cannot be forged by another site. The cookie endpoints also need a custom header, which a foreign origin can only send after a CORS preflight that is refused.
- Every request checks the cached account status, so a suspension works at once although tokens are stateless.
- Logging out revokes the refresh token. An access token copied before that stays valid for up to 15 minutes.
- Login, registration and refresh are rate limited per address, in Redis or, without Redis, per instance.

## Observability

- `/actuator` listens on its own port (8081) that is not published. nginx forwards only `/api` and `/ws`.
- Every response carries `X-Correlation-ID`; the same id is in error bodies and in every log line (JSON in Docker).
- Metrics: request histograms, connection pool, JVM, and cache hits. The Grafana dashboard is provisioned from `monitoring/`.
- Readiness depends on the database, not on Redis.
