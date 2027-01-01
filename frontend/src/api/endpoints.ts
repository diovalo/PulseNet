import { api } from './client';
import type {
  AdminUser,
  Attachment,
  AuditEntry,
  CurrentUser,
  Decision,
  Engagement,
  Notification,
  NotificationPreferences,
  Page,
  PlatformStats,
  Post,
  Profile,
  Relationship,
  Report,
  ReportReason,
  ReportStatus,
  Session,
  TagCount,
  TokenResponse,
  TrendingTag,
  UploadedMedia,
  UserSummary,
} from './types';

type Cursor = string | null;
export type FeedKind = 'following' | 'discover' | 'latest' | 'trending';

const at = (name: string) => encodeURIComponent(name);

export const auth = {
  register: (body: { username: string; email: string; displayName: string; password: string }) =>
    api<TokenResponse>('/auth/register', { method: 'POST', body }),
  login: (body: { login: string; password: string }) =>
    api<TokenResponse>('/auth/login', { method: 'POST', body }),
  logout: () => api<void>('/auth/logout', { method: 'POST' }),
  me: () => api<CurrentUser>('/auth/me'),
  sessions: () => api<Session[]>('/auth/sessions'),
  revokeSession: (id: string) => api<void>(`/auth/sessions/${id}`, { method: 'DELETE' }),
  changePassword: (body: { currentPassword: string; newPassword: string }) =>
    api<void>('/auth/password', { method: 'PUT', body }),
  deactivate: (password: string) =>
    api<void>('/auth/deactivate', { method: 'POST', body: { password } }),
};

export const users = {
  profile: (username: string) => api<Profile>(`/users/${at(username)}`),
  update: (body: { displayName: string; bio: string; location: string; website: string }) =>
    api<Profile>('/users/me', { method: 'PUT', body }),
  setImage: (kind: 'avatar' | 'cover', mediaId: string | null) =>
    mediaId
      ? api<Profile>(`/users/me/${kind}`, { method: 'PUT', body: { mediaId } })
      : api<Profile>(`/users/me/${kind}`, { method: 'DELETE' }),
  posts: (username: string, replies: boolean, cursor: Cursor) =>
    api<Page<Post>>(`/users/${at(username)}/posts`, { query: { replies, cursor } }),
  list: (username: string, kind: 'followers' | 'following', cursor: Cursor) =>
    api<Page<UserSummary>>(`/users/${at(username)}/${kind}`, { query: { cursor } }),
  follow: (id: number, follow: boolean) =>
    api<Relationship>(`/users/${id}/follow`, { method: follow ? 'POST' : 'DELETE' }),
  block: (id: number, block: boolean) =>
    api<Relationship>(`/users/${id}/block`, { method: block ? 'POST' : 'DELETE' }),
  blocked: () => api<UserSummary[]>('/users/me/blocks'),
  suggestions: (limit: number) => api<UserSummary[]>('/users/suggestions', { query: { limit } }),
  report: (id: number, reason: ReportReason, details: string) =>
    api<void>(`/users/${id}/reports`, { method: 'POST', body: { reason, details } }),
};

export const posts = {
  feed: (kind: FeedKind, cursor: Cursor, limit?: number) =>
    api<Page<Post>>(`/feed/${kind}`, { query: { cursor, limit } }),
  get: (id: number) => api<Post>(`/posts/${id}`),
  thread: (id: number) => api<Post[]>(`/posts/${id}/thread`),
  replies: (id: number, cursor: Cursor) =>
    api<Page<Post>>(`/posts/${id}/replies`, { query: { cursor } }),
  create: (body: { content: string; quoteOfId?: number; media: Attachment[] }) =>
    api<Post>('/posts', { method: 'POST', body }),
  reply: (parentId: number, body: { content: string; media: Attachment[] }) =>
    api<Post>(`/posts/${parentId}/replies`, { method: 'POST', body }),
  edit: (id: number, content: string) =>
    api<Post>(`/posts/${id}`, { method: 'PUT', body: { content } }),
  remove: (id: number) => api<void>(`/posts/${id}`, { method: 'DELETE' }),
  like: (id: number, on: boolean) =>
    api<Engagement>(`/posts/${id}/likes`, { method: on ? 'POST' : 'DELETE' }),
  repost: (id: number, on: boolean) =>
    api<Engagement>(`/posts/${id}/reposts`, { method: on ? 'POST' : 'DELETE' }),
  bookmark: (id: number, on: boolean) =>
    api<void>(`/bookmarks/${id}`, { method: on ? 'POST' : 'DELETE' }),
  bookmarks: (cursor: Cursor) => api<Page<Post>>('/bookmarks', { query: { cursor } }),
  byHashtag: (tag: string, cursor: Cursor) =>
    api<Page<Post>>(`/hashtags/${at(tag)}/posts`, { query: { cursor } }),
  report: (id: number, reason: ReportReason, details: string) =>
    api<void>(`/posts/${id}/reports`, { method: 'POST', body: { reason, details } }),
  upload: (file: File) => {
    const form = new FormData();
    form.set('file', file);
    return api<UploadedMedia>('/media', { method: 'POST', body: form });
  },
};

export const search = {
  users: (q: string, cursor: Cursor, limit?: number) =>
    api<Page<UserSummary>>('/search/users', { query: { q, cursor, limit } }),
  posts: (q: string, cursor: Cursor) => api<Page<Post>>('/search/posts', { query: { q, cursor } }),
  hashtags: (q: string, cursor: Cursor) =>
    api<Page<TagCount>>('/search/hashtags', { query: { q, cursor } }),
  trending: (limit: number) => api<TrendingTag[]>('/hashtags/trending', { query: { limit } }),
  recent: () => api<string[]>('/search/recent'),
  remember: (query: string) => api<string[]>('/search/recent', { method: 'POST', body: { query } }),
  forget: (q?: string) => api<void>('/search/recent', { method: 'DELETE', query: { q } }),
};

export const notifications = {
  list: (cursor: Cursor) => api<Page<Notification>>('/notifications', { query: { cursor } }),
  unread: () => api<{ count: number }>('/notifications/unread-count'),
  markRead: (id: number) => api<void>(`/notifications/${id}/read`, { method: 'PATCH' }),
  markAllRead: () => api<void>('/notifications/read-all', { method: 'POST' }),
  preferences: () => api<NotificationPreferences>('/notifications/preferences'),
  savePreferences: (body: NotificationPreferences) =>
    api<NotificationPreferences>('/notifications/preferences', { method: 'PUT', body }),
};

export const admin = {
  stats: () => api<PlatformStats>('/admin/stats'),
  users: (q: string, status: string, cursor: Cursor) =>
    api<Page<AdminUser>>('/admin/users', { query: { q, status, cursor } }),
  suspend: (id: number, note: string) =>
    api<void>(`/admin/users/${id}/suspend`, { method: 'POST', body: { note } }),
  reinstate: (id: number, note: string) =>
    api<void>(`/admin/users/${id}/reinstate`, { method: 'POST', body: { note } }),
  reports: (status: ReportStatus, cursor: Cursor) =>
    api<Page<Report>>('/admin/reports', { query: { status, cursor } }),
  resolve: (id: number, decision: Decision, note: string) =>
    api<void>(`/admin/reports/${id}/resolve`, { method: 'POST', body: { decision, note } }),
  audit: (cursor: Cursor) => api<Page<AuditEntry>>('/admin/audit', { query: { cursor } }),
};
