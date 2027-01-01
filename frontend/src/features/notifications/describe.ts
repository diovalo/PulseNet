import type { Notification } from '../../api/types';

const VERBS: Record<Notification['type'], string> = {
  FOLLOW: 'followed you',
  LIKE: 'liked your post',
  REPLY: 'replied to you',
  REPOST: 'reposted your post',
  QUOTE: 'quoted your post',
  MENTION: 'mentioned you',
};

export const verbOf = (notification: Notification) => VERBS[notification.type];

export const describeNotification = (notification: Notification) =>
  `${notification.actor.displayName} ${verbOf(notification)}`;

export const notificationHref = (notification: Notification) =>
  notification.postId ? `/post/${notification.postId}` : `/u/${notification.actor.username}`;
