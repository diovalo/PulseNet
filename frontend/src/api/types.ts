export interface Page<T> {
  items: T[];
  nextCursor: string | null;
}

export interface Author {
  id: number;
  username: string;
  displayName: string;
  avatarUrl: string | null;
}

export interface CurrentUser extends Author {
  email: string;
  roles: ('USER' | 'ADMIN')[];
}

export interface TokenResponse {
  accessToken: string;
  expiresAt: string;
  user: CurrentUser;
}

export interface Relationship {
  isMe: boolean;
  following: boolean;
  followsYou: boolean;
  blocked: boolean;
}

export interface Profile extends Author {
  bio: string;
  location: string;
  website: string;
  coverUrl: string | null;
  followerCount: number;
  followingCount: number;
  postCount: number;
  joinedAt: string;
  viewer: Relationship | null;
}

export interface UserSummary extends Author {
  bio: string;
  following: boolean;
  isMe: boolean;
}

export interface PostMedia {
  url: string;
  altText: string;
  width: number;
  height: number;
}

export interface Quote {
  id: number;
  available: boolean;
  author: Author | null;
  content: string;
  media: PostMedia[];
  createdAt: string;
}

export interface Post {
  id: number;
  author: Author | null;
  content: string;
  parentId: number | null;
  rootId: number | null;
  replyToUsername: string | null;
  quote: Quote | null;
  media: PostMedia[];
  likeCount: number;
  replyCount: number;
  repostCount: number;
  quoteCount: number;
  createdAt: string;
  editedAt: string | null;
  deleted: boolean;
  liked: boolean;
  reposted: boolean;
  bookmarked: boolean;
  repostedBy: Author | null;
}

export interface Engagement {
  postId: number;
  likeCount: number;
  repostCount: number;
  liked: boolean;
  reposted: boolean;
}

export interface UploadedMedia {
  id: string;
  url: string;
  width: number;
  height: number;
}

export interface Attachment {
  mediaId: string;
  altText: string;
}

export interface TagCount {
  tag: string;
  postCount: number;
}

export interface TrendingTag extends TagCount {
  authorCount: number;
}

export type NotificationType = 'FOLLOW' | 'LIKE' | 'REPLY' | 'REPOST' | 'QUOTE' | 'MENTION';

export interface Notification {
  id: number;
  type: NotificationType;
  actor: Author;
  postId: number | null;
  postExcerpt: string | null;
  createdAt: string;
  read: boolean;
}

export interface NotificationPreferences {
  follows: boolean;
  likes: boolean;
  replies: boolean;
  reposts: boolean;
  mentions: boolean;
}

export interface Session {
  id: string;
  userAgent: string | null;
  ipAddress: string | null;
  lastActiveAt: string;
  expiresAt: string;
  current: boolean;
}

export type ReportReason = 'SPAM' | 'HARASSMENT' | 'HATE' | 'MISINFORMATION' | 'OTHER';
export type ReportStatus = 'OPEN' | 'ACTIONED' | 'DISMISSED';
export type Decision = 'DISMISS' | 'REMOVE_POST' | 'SUSPEND_USER';

export interface Report {
  id: number;
  reason: ReportReason;
  details: string;
  status: ReportStatus;
  createdAt: string;
  reporter: string;
  reportedUserId: number;
  reportedUser: string;
  postId: number | null;
  postContent: string | null;
  postDeleted: boolean;
  resolvedBy: string | null;
  resolvedAt: string | null;
}

export interface AuditEntry {
  id: number;
  action: 'REMOVE_POST' | 'SUSPEND_USER' | 'REINSTATE_USER' | 'DISMISS_REPORT';
  moderator: string;
  targetUser: string;
  targetPostId: number | null;
  reportId: number | null;
  note: string;
  createdAt: string;
}

export interface AdminUser {
  id: number;
  username: string;
  displayName: string;
  email: string;
  status: 'ACTIVE' | 'DEACTIVATED' | 'SUSPENDED';
  origin: 'REGISTERED' | 'SEEDED';
  admin: boolean;
  postCount: number;
  followerCount: number;
  createdAt: string;
}

export interface PlatformStats {
  registeredUsers: number;
  seededUsers: number;
  suspendedUsers: number;
  posts: number;
  replies: number;
  likes: number;
  reposts: number;
  follows: number;
  openReports: number;
  connectedClients: number;
  postsPerDay: { day: string; posts: number }[];
}
