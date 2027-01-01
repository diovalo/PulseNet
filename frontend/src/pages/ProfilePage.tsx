import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Ban, CalendarDays, Flag, Link as LinkIcon, MapPin } from 'lucide-react';
import { useState } from 'react';
import { Link, useParams, useSearchParams } from 'react-router';
import { ApiError, messageOf } from '../api/client';
import { users } from '../api/endpoints';
import type { Profile } from '../api/types';
import { useAuth } from '../auth/AuthProvider';
import { Avatar } from '../components/Avatar';
import { Menu } from '../components/Menu';
import {
  Button,
  ConfirmDialog,
  EmptyState,
  ErrorState,
  PageHeader,
  Skeleton,
  Tabs,
} from '../components/ui';
import { ReportDialog } from '../features/moderation/ReportDialog';
import { PostList } from '../features/posts/PostList';
import { RichText } from '../features/posts/RichText';
import { FollowButton } from '../features/users/FollowButton';
import { formatCount, joinedDate } from '../lib/format';
import { dropPosts } from '../lib/postCache';
import { showToast } from '../lib/toast';

export function ProfilePage() {
  const username = (useParams().username ?? '').toLowerCase();
  const [params, setParams] = useSearchParams();
  const tab = params.get('tab') === 'replies' ? 'replies' : 'posts';
  const {
    data: profile,
    error,
    isPending,
    refetch,
  } = useQuery({
    queryKey: ['profile', username],
    queryFn: () => users.profile(username),
  });

  if (isPending) {
    return (
      <>
        <PageHeader title={`@${username}`} back />
        <Skeleton />
      </>
    );
  }
  if (!profile) {
    return (
      <>
        <PageHeader title="Profile" back />
        {error instanceof ApiError && error.status === 404 ? (
          <EmptyState title="This account does not exist">
            The link may be old, or the account is no longer active.
          </EmptyState>
        ) : (
          <ErrorState error={error} onRetry={() => void refetch()} />
        )}
      </>
    );
  }
  return (
    <>
      <PageHeader title={profile.displayName} back />
      <ProfileHeader profile={profile} />
      <div className="border-b">
        <Tabs
          label="Posts or replies"
          items={[
            { value: 'posts', label: 'Posts' },
            { value: 'replies', label: 'Replies' },
          ]}
          value={tab}
          onChange={(value) =>
            setParams(value === 'replies' ? { tab: value } : {}, { replace: true })
          }
        />
      </div>
      {profile.viewer?.blocked ? (
        <EmptyState title={`You blocked @${profile.username}`}>
          Unblock the account to see its posts again.
        </EmptyState>
      ) : (
        <PostList
          key={`${username}-${tab}`}
          queryKey={['user', username, tab]}
          load={(cursor) => users.posts(username, tab === 'replies', cursor)}
          empty={
            <EmptyState title={tab === 'posts' ? 'No posts yet' : 'No replies yet'}>
              {profile.viewer?.isMe
                ? 'What you write will show up here.'
                : `When @${profile.username} writes something, it will show up here.`}
            </EmptyState>
          }
        />
      )}
    </>
  );
}

function ProfileHeader({ profile }: { profile: Profile }) {
  const { viewer } = profile;
  return (
    <section aria-label="About this account" className="border-b pb-4">
      {profile.coverUrl ? (
        <img src={profile.coverUrl} alt="" className="aspect-[3/1] w-full bg-line object-cover" />
      ) : (
        <div className="aspect-[4/1] w-full bg-accent-soft" />
      )}
      <div className="px-4 sm:px-5">
        <div className="flex items-end justify-between gap-3">
          <Avatar user={profile} size="xl" className="-mt-12 border-4 border-surface" />
          <div className="flex items-center gap-2 pt-3">
            {viewer?.isMe ? (
              <Link
                to="/settings/profile"
                className="inline-flex min-h-10 items-center rounded-md border px-4 font-semibold hover:bg-hover"
              >
                Edit profile
              </Link>
            ) : (
              <ForeignActions profile={profile} />
            )}
          </div>
        </div>
        <h2 className="mt-3 text-2xl">{profile.displayName}</h2>
        <p className="text-muted">
          @{profile.username}
          {viewer?.followsYou && (
            <span className="ml-2 rounded bg-canvas px-1.5 py-0.5 text-sm">Follows you</span>
          )}
        </p>
        {profile.bio && <RichText content={profile.bio} className="mt-3" />}
        <ul className="mt-3 flex flex-wrap gap-x-5 gap-y-1 text-[0.95rem] text-muted">
          {profile.location && (
            <li className="flex items-center gap-1.5">
              <MapPin aria-hidden className="size-4" /> {profile.location}
            </li>
          )}
          {profile.website && (
            <li className="flex min-w-0 items-center gap-1.5">
              <LinkIcon aria-hidden className="size-4 shrink-0" />
              <a
                href={profile.website}
                target="_blank"
                rel="noopener noreferrer nofollow me"
                className="truncate link"
              >
                {profile.website.replace(/^https?:\/\//, '')}
              </a>
            </li>
          )}
          <li className="flex items-center gap-1.5">
            <CalendarDays aria-hidden className="size-4" /> Joined {joinedDate(profile.joinedAt)}
          </li>
        </ul>
        <ul className="mt-3 flex gap-5">
          <Count value={profile.postCount} label="Posts" />
          <Count
            value={profile.followingCount}
            label="Following"
            to={`/u/${profile.username}/following`}
          />
          <Count
            value={profile.followerCount}
            label="Followers"
            to={`/u/${profile.username}/followers`}
          />
        </ul>
      </div>
    </section>
  );
}

function Count({ value, label, to }: { value: number; label: string; to?: string }) {
  const content = (
    <>
      <strong className="font-semibold tabular-nums">{formatCount(value)}</strong>{' '}
      <span className="text-muted">{label}</span>
    </>
  );
  return (
    <li>
      {to ? (
        <Link to={to} className="hover:underline">
          {content}
        </Link>
      ) : (
        content
      )}
    </li>
  );
}

function ForeignActions({ profile }: { profile: Profile }) {
  const { user } = useAuth();
  const client = useQueryClient();
  const [dialog, setDialog] = useState<'block' | 'report' | null>(null);
  const blocked = profile.viewer?.blocked ?? false;
  const block = useMutation({
    mutationFn: (next: boolean) => users.block(profile.id, next),
    onSuccess: (viewer, next) => {
      client.setQueryData<Profile>(['profile', profile.username], { ...profile, viewer });
      if (next) dropPosts(client, (post) => post.author?.id === profile.id);
      for (const queryKey of [['posts'], ['users'], ['notifications'], ['unread'], ['profile']]) {
        void client.invalidateQueries({ queryKey });
      }
      showToast(next ? `@${profile.username} is blocked` : `@${profile.username} is unblocked`);
      setDialog(null);
    },
    onError: (error) => showToast(messageOf(error), { tone: 'error' }),
  });

  return (
    <>
      {user && (
        <Menu
          label="More options for this account"
          items={[
            { label: 'Report account', icon: Flag, onSelect: () => setDialog('report') },
            ...(blocked
              ? []
              : [
                  {
                    label: 'Block account',
                    icon: Ban,
                    danger: true,
                    onSelect: () => setDialog('block'),
                  },
                ]),
          ]}
        />
      )}
      {blocked ? (
        <Button variant="outline" busy={block.isPending} onClick={() => block.mutate(false)}>
          Unblock
        </Button>
      ) : (
        <FollowButton
          id={profile.id}
          username={profile.username}
          following={profile.viewer?.following ?? false}
        />
      )}
      {dialog === 'block' && (
        <ConfirmDialog
          title={`Block @${profile.username}?`}
          text="You will no longer see each other's posts, and you will stop following each other."
          action="Block account"
          busy={block.isPending}
          onConfirm={() => block.mutate(true)}
          onClose={() => setDialog(null)}
        />
      )}
      {dialog === 'report' && (
        <ReportDialog target={{ kind: 'user', id: profile.id }} onClose={() => setDialog(null)} />
      )}
    </>
  );
}
