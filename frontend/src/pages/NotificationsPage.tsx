import { useInfiniteQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import {
  AtSign,
  Heart,
  MessageCircle,
  Quote,
  Repeat2,
  UserPlus,
  type LucideIcon,
} from 'lucide-react';
import { Link } from 'react-router';
import { messageOf } from '../api/client';
import { notifications } from '../api/endpoints';
import type { Notification, NotificationType } from '../api/types';
import { Avatar } from '../components/Avatar';
import { InfiniteList } from '../components/InfiniteList';
import { Button, cx, EmptyState, PageHeader } from '../components/ui';
import { notificationHref, verbOf } from '../features/notifications/describe';
import { timeAgo } from '../lib/format';
import { showToast } from '../lib/toast';

const ICONS: Record<NotificationType, [LucideIcon, string]> = {
  FOLLOW: [UserPlus, 'text-accent-text'],
  LIKE: [Heart, 'text-like'],
  REPLY: [MessageCircle, 'text-accent-text'],
  REPOST: [Repeat2, 'text-repost'],
  QUOTE: [Quote, 'text-repost'],
  MENTION: [AtSign, 'text-accent-text'],
};

export function NotificationsPage() {
  const client = useQueryClient();
  const query = useInfiniteQuery({
    queryKey: ['notifications'],
    queryFn: ({ pageParam }) => notifications.list(pageParam),
    initialPageParam: null as string | null,
    getNextPageParam: (last) => last.nextCursor,
  });
  const refetch = () => {
    void client.invalidateQueries({ queryKey: ['notifications'] });
    void client.invalidateQueries({ queryKey: ['unread'] });
  };
  const markRead = useMutation({ mutationFn: notifications.markRead, onSuccess: refetch });
  const markAll = useMutation({
    mutationFn: notifications.markAllRead,
    onSuccess: refetch,
    onError: (error) => showToast(messageOf(error), { tone: 'error' }),
  });
  const anyUnread = query.data?.pages.some((page) => page.items.some((item) => !item.read));

  return (
    <>
      <PageHeader title="Notifications" />
      {anyUnread && (
        <div className="flex justify-end border-b px-4 py-2 sm:px-5">
          <Button variant="outline" busy={markAll.isPending} onClick={() => markAll.mutate()}>
            Mark all as read
          </Button>
        </div>
      )}
      <InfiniteList
        query={query}
        empty={
          <EmptyState title="No notifications yet">
            Likes, replies, mentions and new followers will show up here.
          </EmptyState>
        }
        render={(item) => (
          <Row key={item.id} item={item} onOpen={() => !item.read && markRead.mutate(item.id)} />
        )}
      />
    </>
  );
}

function Row({ item, onOpen }: { item: Notification; onOpen: () => void }) {
  const [Icon, tone] = ICONS[item.type];
  return (
    <Link
      to={notificationHref(item)}
      onClick={onOpen}
      className={cx(
        'flex gap-3 border-b px-4 py-3.5 sm:px-5',
        item.read ? 'hover:bg-hover' : 'bg-accent-soft/60 hover:bg-accent-soft',
      )}
    >
      <Icon aria-hidden className={cx('mt-2.5 size-5 shrink-0', tone)} />
      <Avatar user={item.actor} />
      <span className="min-w-0 flex-1">
        <span className="flex gap-3">
          <span className="flex-1">
            <strong className="font-semibold">{item.actor.displayName}</strong> {verbOf(item)}
            {!item.read && <span className="sr-only"> (unread)</span>}
          </span>
          <time dateTime={item.createdAt} className="shrink-0 text-sm text-muted">
            {timeAgo(item.createdAt)}
          </time>
        </span>
        {item.postExcerpt && (
          <span className="mt-0.5 line-clamp-2 text-muted">{item.postExcerpt}</span>
        )}
      </span>
    </Link>
  );
}
