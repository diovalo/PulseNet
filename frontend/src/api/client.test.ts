import { http, HttpResponse } from 'msw';
import { beforeEach, describe, expect, it } from 'vitest';
import { API, problem, server, session } from '../test/server';
import { accessToken, api, ApiError, restoreSession, setSession } from './client';

beforeEach(() => setSession(null));

describe('api client', () => {
  it('sends the token and leaves out empty query parameters', async () => {
    setSession(session());
    let seen: Request | undefined;
    server.use(
      http.get(`${API}/thing`, ({ request }) => {
        seen = request;
        return HttpResponse.json({ ok: true });
      }),
    );
    await api('/thing', { query: { cursor: null, q: 'a b', empty: '' } });
    expect(new URL(seen!.url).search).toBe('?q=a+b');
    expect(seen!.headers.get('Authorization')).toBe('Bearer token-1');
  });

  it('refreshes once for parallel requests when the token is about to expire', async () => {
    let refreshes = 0;
    server.use(
      http.post(`${API}/auth/refresh`, () => {
        refreshes++;
        return HttpResponse.json({ ...session(), accessToken: 'token-2' });
      }),
      http.get(`${API}/thing`, ({ request }) =>
        HttpResponse.json(request.headers.get('Authorization')),
      ),
    );
    setSession(session(undefined, 5_000));
    const answers = await Promise.all([api('/thing'), api('/thing'), api('/thing')]);
    expect(refreshes).toBe(1);
    expect(answers).toEqual(Array(3).fill('Bearer token-2'));
  });

  it('retries once after the server rejected the token', async () => {
    let calls = 0;
    server.use(
      http.get(`${API}/thing`, () =>
        ++calls === 1 ? problem(401, 'UNAUTHENTICATED', 'x') : HttpResponse.json('fine'),
      ),
    );
    setSession(session());
    await expect(api('/thing')).resolves.toBe('fine');
    expect(calls).toBe(2);
  });

  it('ends the session when the refresh token is no longer valid', async () => {
    server.use(http.post(`${API}/auth/refresh`, () => problem(401, 'SESSION_EXPIRED', 'x')));
    setSession(session(undefined, 5_000));
    await expect(accessToken()).resolves.toBeNull();
  });

  it('does not ask for a session this browser never had', async () => {
    let refreshes = 0;
    server.use(
      http.post(`${API}/auth/refresh`, () => {
        refreshes++;
        return HttpResponse.json(session());
      }),
    );
    await expect(restoreSession()).resolves.toBeNull();
    expect(refreshes).toBe(0);
  });

  it('turns problem documents and network failures into ApiError', async () => {
    server.use(
      http.get(`${API}/bad`, () =>
        problem(400, 'VALIDATION_FAILED', 'Check', { name: 'Too long' }),
      ),
      http.get(`${API}/down`, () => HttpResponse.error()),
      http.get(`${API}/html`, () => new HttpResponse('<h1>Bad gateway</h1>', { status: 502 })),
    );
    await expect(api('/bad')).rejects.toMatchObject({
      status: 400,
      code: 'VALIDATION_FAILED',
      fields: { name: 'Too long' },
    });
    await expect(api('/down')).rejects.toMatchObject({ status: 0, code: 'NETWORK' });
    await expect(api('/html')).rejects.toBeInstanceOf(ApiError);
  });
});
