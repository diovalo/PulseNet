<div align="center">

<img src="assets/hero.png" alt="PulseNet: home feed in light and dark mode and a profile on a phone" width="100%">

<h3>Feeds, threads, search, live notifications and moderation.<br>One command to run it. Real measurements to back it up.</h3>

[![Java 21](https://img.shields.io/badge/Java-21-3d4fe0?logo=openjdk&logoColor=white)](backend)
[![Spring Boot 4](https://img.shields.io/badge/Spring_Boot-4-3d4fe0?logo=springboot&logoColor=white)](backend/pom.xml)
[![PostgreSQL 17](https://img.shields.io/badge/PostgreSQL-17-3d4fe0?logo=postgresql&logoColor=white)](docs/architecture/erd.md)
[![Redis 7](https://img.shields.io/badge/Redis-7-3d4fe0?logo=redis&logoColor=white)](docs/architecture/README.md#caching)
[![React 19](https://img.shields.io/badge/React-19-3d4fe0?logo=react&logoColor=white)](frontend)
[![TypeScript](https://img.shields.io/badge/TypeScript-strict-3d4fe0?logo=typescript&logoColor=white)](frontend/tsconfig.json)
<br>
[![291 tests](https://img.shields.io/badge/tests-291-0b7559)](#-tests)
[![97% backend line coverage](https://img.shields.io/badge/backend_coverage-97%25-0b7559)](#-tests)
[![MIT License](https://img.shields.io/badge/license-MIT-566080)](LICENSE)

[**Quick start**](#-quick-start) ·
[**Tour**](#-tour) ·
[**Features**](#-features) ·
[**Performance**](#-performance) ·
[**Architecture**](#%EF%B8%8F-architecture) ·
[**API**](docs/api/README.md)

</div>

---

PulseNet is a social network for short posts that you can run, read and take apart. It covers what example projects often leave out: simultaneous clicks, lost connections, failing caches, abuse reports, and queries that stay fast with 100,000 posts.

## 🚀 Quick start

You only need [Docker](https://docs.docker.com/get-started/get-docker/). Clone this repository, then run this in its folder:

```bash
docker compose up --build
```

Open **<http://localhost:3080>** and log in:

| Account | Password | For |
| --- | --- | --- |
| `demo` | `pulse-demo-2026` | the social network |
| `demo_admin` | `pulse-demo-2026` | the same, plus the admin area |

The first start creates 50 fictional people with 500 posts and 2,000 interactions, so there is something to see right away. Everything stays on your computer.

## 🎬 Tour

<div align="center">

![Logging in, posting, following, liking, replying, a live notification, search, bookmarks and profile editing](docs/screenshots/demo.gif)

</div>

<table>
<tr>
<td width="50%"><img src="docs/screenshots/desktop-thread.png" alt="A conversation with replies"><br><b>Conversations</b> with replies, quotes and reposts</td>
<td width="50%"><img src="docs/screenshots/desktop-profile.png" alt="A profile with cover image"><br><b>Profiles</b> with cover images and followers</td>
</tr>
<tr>
<td><img src="docs/screenshots/desktop-notifications.png" alt="List of notifications"><br><b>Notifications</b> that arrive without reloading</td>
<td><img src="docs/screenshots/desktop-admin-reports.png" alt="Queue of reported posts"><br><b>Moderation</b> with a history nobody can rewrite</td>
</tr>
</table>

<details>
<summary><b>More screenshots: phone, explore, search, statistics, Grafana</b></summary>
<br>
<p align="center">
<img src="docs/screenshots/mobile-home.png" alt="Home feed on a phone" width="24%">
<img src="docs/screenshots/mobile-thread.png" alt="Conversation on a phone" width="24%">
<img src="docs/screenshots/mobile-notifications.png" alt="Notifications on a phone" width="24%">
<img src="docs/screenshots/mobile-profile.png" alt="Profile on a phone" width="24%">
</p>

| Explore | Search |
| --- | --- |
| ![Explore](docs/screenshots/desktop-explore.png) | ![Search](docs/screenshots/desktop-search.png) |
| **Statistics** | **Grafana** |
| ![Statistics](docs/screenshots/desktop-admin-statistics.png) | ![Grafana dashboard](docs/screenshots/grafana.png) |

</details>

## ✨ Features

| | |
| --- | --- |
| 📝 **Posts** | Editing, images with descriptions, hashtags, mentions, threads, reposts, quotes |
| 📰 **Feeds** | Following, discover, latest and trending, with infinite scrolling that never repeats or skips a post |
| 🔔 **Live notifications** | Delivered over WebSocket, stored in the database, with unread count and preferences |
| 🔎 **Search** | People, full text and hashtags, plus recent searches and suggestions |
| 💬 **Interactions** | Likes, bookmarks, follows and blocks that count correctly even when clicked simultaneously |
| 🔐 **Accounts** | Rotating sessions, device list, rate limits, deactivation |
| 🛡️ **Moderation** | Reports, post removal, suspensions that act at once, append-only history |
| 🎨 **Interface** | Light and dark, phone to desktop, keyboard friendly, automatically checked for accessibility |
| 📈 **Operations** | Health checks, metrics, JSON logs with correlation ids, a ready-made Grafana dashboard |

## ⚡ Performance

Measured with 10,000 synthetic users, 100,000 posts and 500,000 interactions: **1.57 million requests, none failed**.

| What changed | Before | After |
| --- | ---: | ---: |
| Following feed query, with the right indexes | 600 ms | **0.90 ms** |
| Following feed p95 under load, after rewriting the query | 114 ms | **52 ms** |
| Trending feed, with Redis | 71 req/s | **1,587 req/s** |
| Trending score, without hidden `numeric` arithmetic | 168 ms | **16 ms** |
| Page after 50,000 posts, cursor instead of `OFFSET` | 12 ms | **0.03 ms** |
| SQL statements for one feed page | 81 | **4** |

**Not everything worked, and that is documented, too.** Caching made public profiles 23 % *slower*, two indexes brought nothing on this data, and the goal of 200 ms for reads was met with 50 virtual users but missed with 100 (256 ms).

<details>
<summary><b>How this was measured</b></summary>
<br>

One 2-core, 8 GiB cloud machine ran the application, the databases and the load generator together. The numbers compare variants with each other; they do not describe production capacity, and virtual users are not people. Each load level ran three times after a warm-up, and the tables show medians.

![Requests per second with and without cache](docs/performance/cache.svg)

[Load test report](docs/performance/BENCHMARKS.md) · [Query plans](docs/performance/QUERY_PLANS.md) · [Raw data](benchmarks/results)

To repeat it, install Node.js 22 and run `./scripts/pulsenet.sh bench` (about 40 minutes).

</details>

## 🏗️ Architecture

```mermaid
flowchart LR
  browser["🖥️ Browser<br/>React, TanStack Query"] -- "JSON, WebSocket" --> nginx["nginx"]
  nginx --> app["Spring Boot<br/>modular monolith"]
  app --> pg[("PostgreSQL<br/>source of truth")]
  app -. "optional" .-> redis[("Redis<br/>cache, limits, pub/sub")]
  app --> files[("Images")]
  monitoring["Prometheus<br/>Grafana"] -- "internal port" --> app
```

Five decisions worth a look:

- **Feeds are assembled when they are read.** The cost depends on how many accounts you follow, not on how many posts exist. [Why not fan-out on write](docs/architecture/README.md#feed-strategy)
- **The database decides whether a like is new.** Primary keys and atomic counters in one transaction, no check-then-insert. [Sequence diagram](docs/architecture/README.md#a-write-request-liking-a-post)
- **No notification gets lost, without Kafka.** It is written in the transaction that causes it. [Why that is enough](docs/decisions/0006-notifications-without-kafka.md)
- **Redis may fail.** The application gets slower and keeps working. [A test starts it without Redis](backend/src/test/java/com/pulsenet/common/RedisOutageIT.java)
- **A stolen session reveals itself.** Reusing an old refresh token logs out every copy. [How it works](docs/architecture/README.md#authentication)

| Read more | |
| --- | --- |
| [Architecture guide](docs/architecture/README.md) | Modules, request flow, caching, authentication |
| [Decision records](docs/decisions/README.md) | Eight decisions with alternatives and drawbacks |
| [Database diagram](docs/architecture/erd.md) | 21 tables, generated from the real schema |
| [API guide](docs/api/README.md) | 68 operations, OpenAPI file, Postman collection |

## 🧪 Tests

| | Passed | Coverage |
| --- | ---: | --- |
| Backend: unit tests, and integration tests with real PostgreSQL and Redis | 125 + 92 | 97.3 % of lines, 87.1 % of branches |
| Frontend (Vitest, Testing Library) | 50 | 57.3 % of lines |
| Browser (Playwright, desktop and phone) | 24 | not measured |

Two browser tests are skipped on purpose, because each applies to only one kind of device. Good places to start reading: [16 people like a post at the same moment](backend/src/test/java/com/pulsenet/interaction/InteractionApiIT.java), and [a feed that must never need more SQL statements](backend/src/test/java/com/pulsenet/feed/QueryCountIT.java).

## 🛠️ Development

You need Docker, Java 21 and Node.js 22.

| Command | |
| --- | --- |
| `./scripts/pulsenet.sh dev` | Start the databases and show how to run backend and frontend with hot reload |
| `./scripts/pulsenet.sh test` | Backend and frontend tests with coverage |
| `./scripts/pulsenet.sh e2e` | Browser tests against the running application |
| `./scripts/pulsenet.sh monitor` | Start with Prometheus and Grafana at <http://localhost:3081> (`admin` / `local-only`) |
| `./scripts/pulsenet.sh` | Everything else |

On Windows, use `powershell -ExecutionPolicy Bypass -File scripts\pulsenet.ps1` with the same commands. API documentation runs at <http://localhost:3080/api/v1/docs>, and all settings are in [`.env.example`](.env.example).

<details>
<summary><b>Before the first browser test</b></summary>
<br>

Run `npx playwright install chromium` in `frontend`. The tests create many accounts, so set `RATE_LIMIT_LOGIN=1000` and `RATE_LIMIT_REGISTER=1000` in `.env` and restart the application.

</details>

<details>
<summary><b>Project structure</b></summary>

```text
backend/      Spring Boot application, one package per business capability
frontend/     React application, component and browser tests
benchmarks/   k6 scenarios, query plans, raw results, report generator
monitoring/   Prometheus configuration and Grafana dashboard
scripts/      everyday commands, documentation export, screenshots
docs/         architecture, decisions, API, performance
```

</details>

## 🧭 What is missing

PulseNet is a portfolio project and not ready for the public internet. It has no e-mail verification or password reset, keeps images on one local disk, hides deleted posts instead of erasing them, and has not been tested with several backend instances. HTTPS has to come from a proxy in front.

Good next steps: password reset by e-mail, object storage for images, and a load test with two instances.

## 🤝 Contributing

Questions, bug reports and pull requests are welcome. Please run `./scripts/pulsenet.sh test` first. If you change a query, the integration tests use a real PostgreSQL, so they will tell you.

## 👤 Author

Built by **Dhawal Kushwaha**.

[![GitHub: diovalo](https://img.shields.io/badge/GitHub-diovalo-3d4fe0?logo=github&logoColor=white)](https://github.com/diovalo)
[![LinkedIn: Dhawal Kushwaha](https://img.shields.io/badge/LinkedIn-Dhawal_Kushwaha-3d4fe0)](https://www.linkedin.com/in/dhawal-kushwaha-67b2241ba/)

---

<div align="center">

**Did you learn something from it? A ⭐ helps others find it, too.**

[MIT License](LICENSE) © Dhawal Kushwaha · All people and posts in the demo are fictional

</div>
