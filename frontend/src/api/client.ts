import type { TokenResponse } from './types';

const BASE = '/api/v1';
const SESSION_HINT = 'pulsenet.session';
/** Refresh a little early, so that a request never starts with a token about to expire. */
const EXPIRY_MARGIN_MS = 30_000;

/** An error answer of the API (RFC 9457 problem document). */
export class ApiError extends Error {
  constructor(
    readonly status: number,
    readonly code: string,
    message: string,
    readonly fields: Record<string, string> = {},
    readonly correlationId?: string,
  ) {
    super(message);
    this.name = 'ApiError';
  }
}

type SessionListener = (session: TokenResponse | null) => void;

/**
 * The access token lives only in this module's memory. Scripts injected into the page cannot read
 * it from storage, and the refresh token is an HttpOnly cookie that JavaScript never sees.
 */
let session: TokenResponse | null = null;
let refreshing: Promise<TokenResponse | null> | null = null;
const listeners = new Set<SessionListener>();

export function onSessionChange(listener: SessionListener): () => void {
  listeners.add(listener);
  return () => listeners.delete(listener);
}

export function setSession(next: TokenResponse | null): void {
  session = next;
  try {
    if (next) localStorage.setItem(SESSION_HINT, '1');
    else localStorage.removeItem(SESSION_HINT);
  } catch {
    // Only an optimisation, see restoreSession.
  }
  listeners.forEach((listener) => listener(next));
}

/** On page load: skips the refresh call when this browser has never signed in. */
export async function restoreSession(): Promise<TokenResponse | null> {
  let mayExist = true;
  try {
    mayExist = localStorage.getItem(SESSION_HINT) !== null;
  } catch {
    // Storage unavailable: just try.
  }
  return mayExist ? refresh() : null;
}

/** All callers in this tab share one request; other tabs wait for the lock. */
function refresh(): Promise<TokenResponse | null> {
  refreshing ??= withCrossTabLock(async () => {
    const response = await fetch(`${BASE}/auth/refresh`, {
      method: 'POST',
      headers: { 'X-PulseNet-Client': 'web' },
    });
    if (response.ok) {
      const next = (await response.json()) as TokenResponse;
      setSession(next);
      return next;
    }
    if (response.status === 401) {
      setSession(null);
      return null;
    }
    throw await toError(response);
  }).finally(() => {
    refreshing = null;
  });
  return refreshing;
}

/** Refresh tokens rotate, so two tabs must not redeem the same one at the same time. */
async function withCrossTabLock<T>(task: () => Promise<T>): Promise<T> {
  return 'locks' in navigator
    ? await navigator.locks.request('pulsenet.refresh', () => task())
    : await task();
}

export async function accessToken(): Promise<string | null> {
  if (!session) return null;
  const expires = new Date(session.expiresAt).getTime();
  if (expires - Date.now() > EXPIRY_MARGIN_MS) return session.accessToken;
  return (await refresh())?.accessToken ?? null;
}

interface RequestOptions {
  method?: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE';
  body?: unknown;
  query?: Record<string, string | number | boolean | null | undefined>;
  signal?: AbortSignal;
}

export async function api<T>(path: string, options: RequestOptions = {}): Promise<T> {
  let response = await send(path, options, await accessToken());
  if (response.status === 401 && session) {
    // The token was rejected although it looked valid, e.g. after a server restart.
    const renewed = await refresh();
    if (renewed) response = await send(path, options, renewed.accessToken);
  }
  if (!response.ok) throw await toError(response);
  const text = await response.text();
  return (text ? JSON.parse(text) : undefined) as T;
}

async function send(
  path: string,
  { method = 'GET', body, query, signal }: RequestOptions,
  token: string | null,
): Promise<Response> {
  const params = new URLSearchParams();
  for (const [key, value] of Object.entries(query ?? {})) {
    if (value !== null && value !== undefined && value !== '') params.set(key, String(value));
  }
  const headers: Record<string, string> = { 'X-PulseNet-Client': 'web' };
  if (token) headers.Authorization = `Bearer ${token}`;
  const isForm = body instanceof FormData;
  if (body !== undefined && !isForm) headers['Content-Type'] = 'application/json';
  try {
    return await fetch(`${BASE}${path}${params.size ? `?${params}` : ''}`, {
      method,
      headers,
      body: body === undefined ? undefined : isForm ? body : JSON.stringify(body),
      signal,
    });
  } catch (error) {
    if (error instanceof DOMException && error.name === 'AbortError') throw error;
    throw new ApiError(0, 'NETWORK', 'PulseNet cannot be reached. Check your connection.');
  }
}

async function toError(response: Response): Promise<ApiError> {
  try {
    const problem = await response.json();
    return new ApiError(
      response.status,
      problem.code ?? 'ERROR',
      problem.detail ?? 'The request failed.',
      problem.errors ?? {},
      problem.correlationId,
    );
  } catch {
    return new ApiError(
      response.status,
      'ERROR',
      response.status === 413
        ? 'The file is too large. Images may be at most 5 MB.'
        : 'The server gave an unexpected answer. Try again.',
    );
  }
}

export function messageOf(error: unknown): string {
  return error instanceof Error ? error.message : 'Something went wrong.';
}
