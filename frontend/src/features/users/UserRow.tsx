import type { ReactNode } from 'react';
import { Link } from 'react-router';
import type { UserSummary } from '../../api/types';
import { Avatar } from '../../components/Avatar';
import { cx } from '../../components/ui';
import { FollowButton } from './FollowButton';

export function UserRow({
  user,
  compact,
  action,
}: {
  user: UserSummary;
  compact?: boolean;
  action?: ReactNode;
}) {
  return (
    <div
      className={cx('flex items-center gap-3', compact ? 'py-2' : 'border-b px-4 py-3.5 sm:px-5')}
    >
      <Link to={`/u/${user.username}`} tabIndex={-1} aria-hidden>
        <Avatar user={user} />
      </Link>
      <div className="min-w-0 flex-1 leading-tight">
        <Link to={`/u/${user.username}`} className="block truncate font-semibold hover:underline">
          {user.displayName}
        </Link>
        <span className="block truncate text-sm text-muted">@{user.username}</span>
        {!compact && user.bio && <p className="mt-1.5 leading-snug">{user.bio}</p>}
      </div>
      {action ?? <FollowButton id={user.id} username={user.username} following={user.following} />}
    </div>
  );
}
