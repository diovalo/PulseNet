# 4. Short-lived JWT and rotating refresh tokens

**Status:** accepted

**Context.** The API should not need a session lookup in PostgreSQL per request, but sessions must be revocable.

**Decision.** A 15-minute access token (HS256, Spring Security's encoder and decoder) in JavaScript memory. An opaque 256-bit refresh token in an HttpOnly, SameSite=Strict cookie; only its SHA-256 hash is stored. Each use replaces it. Using a replaced token again after a grace period of 10 seconds revokes the whole family.

**Alternatives.** Server sessions in Redis would be simpler, but would make Redis a critical dependency. A token in `localStorage` would be readable by any injected script.

**Consequences.** Tokens stay valid for up to 15 minutes after logout. Suspensions do not wait for that: the account status is checked on each request through a cache. HS256 is sufficient while one application issues and verifies tokens; separate services would call for asymmetric keys. The grace period exists because two tabs or a reload during the refresh would otherwise log people out.
