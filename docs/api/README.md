# API

- Interactive documentation: <http://localhost:3080/api/v1/docs> while the application is running
- [All endpoints](endpoints.md)
- [OpenAPI description](openapi.json)
- [Postman collection](pulsenet.postman_collection.json): set the collection variable `password`, run "Sign in with username or e-mail" first, and the token is stored for all other requests

`node scripts/export-docs.mjs` regenerates the last three from the running application.

## Authentication

```http
POST /api/v1/auth/login
Content-Type: application/json

{"login": "demo", "password": "..."}
```

```json
{
  "accessToken": "eyJhbGciOiJIUzI1NiJ9...",
  "expiresAt": "2027-01-01T10:15:00Z",
  "user": {"id": 1, "username": "demo", "displayName": "Dana Falk", "roles": ["USER"]}
}
```

Send the access token as `Authorization: Bearer ...`. The refresh token arrives as an HttpOnly cookie for `/api/v1/auth`. `POST /auth/refresh` and `POST /auth/logout` read that cookie and require the header `X-PulseNet-Client` with any value.

Profiles, posts, public feeds and search can be read without signing in.

## Pagination

```http
GET /api/v1/feed/following?limit=20
```

```json
{"items": [{"id": 755, "content": "..."}], "nextCursor": "731"}
```

Send `nextCursor` back as `cursor` for the next page. `null` means the end. Treat cursors as opaque: depending on the list they are an id or a position. A page can contain fewer items than `limit`, even none, and still have a next page, because hidden posts are left out. `limit` is 1 to 50.

## Errors

All errors use `application/problem+json` (RFC 9457):

```json
{
  "status": 400,
  "title": "Bad Request",
  "detail": "Please check the entered values.",
  "code": "VALIDATION_FAILED",
  "errors": {"content": "Use at most 500 characters"},
  "correlationId": "5586e0b6-e038-4630-b687-8d71a100bde8"
}
```

| Status | Typical codes |
| --- | --- |
| 400 | `VALIDATION_FAILED`, `EMPTY_POST`, `SELF_REFERENCE`, `WRONG_PASSWORD` |
| 401 | `UNAUTHENTICATED`, `INVALID_CREDENTIALS`, `SESSION_EXPIRED` |
| 403 | `FORBIDDEN`, `ACCOUNT_SUSPENDED` |
| 404 | `NOT_FOUND`, also for content that is hidden from the caller |
| 409 | `USERNAME_TAKEN`, `EMAIL_TAKEN`, `STALE_WRITE`, `ALREADY_RESOLVED` |
| 413, 415 | `FILE_TOO_LARGE`, `UNSUPPORTED_IMAGE` |
| 429 | `RATE_LIMITED`, with a `Retry-After` header |

`code` is stable and meant for programs, `detail` is meant for people.

## Live notifications

Connect with STOMP over WebSocket to `/ws`, send `Authorization: Bearer <access token>` in the `CONNECT` frame, and subscribe to `/user/queue/notifications`. Each message has the same format as an item of `GET /notifications`. Everything else is refused. After a reconnect, fetch the list: missed messages are not sent again.
