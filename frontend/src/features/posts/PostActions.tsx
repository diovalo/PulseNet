import { Bookmark, Heart, MessageCircle, Quote, Repeat2, type LucideIcon } from 'lucide-react';
import { useNavigate } from 'react-router';
import type { Post } from '../../api/types';
import { useAuth } from '../../auth/AuthProvider';
import { cx } from '../../components/ui';
import { formatCount } from '../../lib/format';
import { useCompose } from './ComposeProvider';
import { usePostActions } from './usePostActions';

function Action({
  icon: Icon,
  label,
  count,
  active,
  tone,
  onClick,
}: {
  icon: LucideIcon;
  label: string;
  count?: number;
  active?: boolean;
  tone: string;
  onClick: () => void;
}) {
  return (
    <button
      type="button"
      aria-label={count ? `${label}, ${count}` : label}
      aria-pressed={active}
      onClick={onClick}
      className={cx(
        'inline-flex min-h-10 min-w-10 items-center gap-1.5 rounded-md px-2 text-sm tabular-nums transition-colors hover:bg-canvas',
        active ? tone : 'text-muted hover:text-ink',
      )}
    >
      <Icon aria-hidden className={cx('size-[1.15rem]', active && 'fill-current/20')} />
      {count ? formatCount(count) : null}
    </button>
  );
}

export function PostActions({ post }: { post: Post }) {
  const { user } = useAuth();
  const navigate = useNavigate();
  const { openQuote } = useCompose();
  const { toggle } = usePostActions(post);
  const href = `/post/${post.id}`;
  return (
    <div className="-ml-2 flex items-center justify-between sm:max-w-md">
      <Action
        icon={MessageCircle}
        label="Reply"
        count={post.replyCount}
        tone="text-ink"
        onClick={() => void navigate(href, { state: { reply: true } })}
      />
      <Action
        icon={Repeat2}
        label="Repost"
        count={post.repostCount}
        active={post.reposted}
        tone="text-repost"
        onClick={() => toggle('repost', !post.reposted)}
      />
      <Action
        icon={Quote}
        label="Quote"
        count={post.quoteCount}
        tone="text-ink"
        onClick={() => (user ? openQuote(post) : void navigate('/login'))}
      />
      <Action
        icon={Heart}
        label="Like"
        count={post.likeCount}
        active={post.liked}
        tone="text-like"
        onClick={() => toggle('like', !post.liked)}
      />
      <Action
        icon={Bookmark}
        label="Bookmark"
        active={post.bookmarked}
        tone="text-accent-text"
        onClick={() => toggle('bookmark', !post.bookmarked)}
      />
    </div>
  );
}
