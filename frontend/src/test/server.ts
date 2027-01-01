import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import type { CurrentUser, Post, TokenResponse } from '../api/types';

export const API = '*/api/v1';

export const me: CurrentUser = {
  id: 1,
  username: 'dana',
  displayName: 'Dana Falk',
  avatarUrl: null,
  email: 'dana@example.org',
  roles: ['USER'],
};

export const session = (user = me, lifetimeMs = 900_000): TokenResponse => ({
  accessToken: 'token-1',
  expiresAt: new Date(Date.now() + lifetimeMs).toISOString(),
  user,
});

export const post = (id: number, patch: Partial<Post> = {}): Post => ({
  id,
  author: { id: 2, username: 'lena', displayName: 'Lena Brandt', avatarUrl: null },
  content: `Post number ${id}`,
  parentId: null,
  rootId: null,
  replyToUsername: null,
  quote: null,
  media: [],
  likeCount: 3,
  replyCount: 0,
  repostCount: 0,
  quoteCount: 0,
  createdAt: new Date().toISOString(),
  editedAt: null,
  deleted: false,
  liked: false,
  reposted: false,
  bookmarked: false,
  repostedBy: null,
  ...patch,
});

export const page = <T>(items: T[], nextCursor: string | null = null) => ({ items, nextCursor });

export const problem = (status: number, code: string, detail: string, errors = {}) =>
  HttpResponse.json({ status, code, detail, errors }, { status });

/** A signed-in user with an empty network; tests add what they need. */
export const server = setupServer(
  http.post(`${API}/auth/refresh`, () => HttpResponse.json(session())),
  http.get(`${API}/notifications/unread-count`, () => HttpResponse.json({ count: 0 })),
  http.get(`${API}/hashtags/trending`, () => HttpResponse.json([])),
  http.get(`${API}/users/suggestions`, () => HttpResponse.json([])),
  http.get(`${API}/search/recent`, () => HttpResponse.json([])),
  http.get(`${API}/feed/:kind`, () => HttpResponse.json(page([]))),
);
