import { Repeat2 } from 'lucide-react';
import type { MouseEvent } from 'react';
import { Link, useNavigate } from 'react-router';
import type { Post, Quote } from '../../api/types';
import { Avatar } from '../../components/Avatar';
import { cx } from '../../components/ui';
import { fullDate, timeAgo } from '../../lib/format';
import { PostActions } from './PostActions';
import { PostMedia } from './PostMedia';
import { PostMenu } from './PostMenu';
import { RichText } from './RichText';

/** `threadLine` draws the conversation line down to the next post. */
export function PostItem({ post, threadLine }: { post: Post; threadLine?: boolean }) {
  const navigate = useNavigate();
  if (post.deleted || !post.author) return <Tombstone post={post} threadLine={threadLine} />;
  const { author } = post;
  const href = `/post/${post.id}`;

  /** The whole row is a mouse shortcut. Keyboard users reach the same page through the time link. */
  const openPost = (event: MouseEvent) => {
    const interactive = (event.target as Element).closest('a, button, dialog, [role=menu]');
    if (!interactive && !window.getSelection()?.toString()) void navigate(href);
  };

  return (
    <article
      aria-label={`Post by ${author.displayName}`}
      onClick={openPost}
      className={cx('cursor-pointer px-4 pt-3.5 hover:bg-hover sm:px-5', !threadLine && 'border-b')}
    >
      {post.repostedBy && (
        <p className="mb-1.5 ml-[3.5rem] flex items-center gap-1.5 text-sm text-muted">
          <Repeat2 aria-hidden className="size-4 text-repost" />
          <Link to={`/u/${post.repostedBy.username}`} className="hover:underline">
            {post.repostedBy.displayName} reposted
          </Link>
        </p>
      )}
      <div className="flex gap-3">
        <div className="flex flex-col items-center">
          <Link to={`/u/${author.username}`} tabIndex={-1} aria-hidden>
            <Avatar user={author} />
          </Link>
          {threadLine && <span className="mt-2 w-0.5 flex-1 bg-line" />}
        </div>
        <div className="min-w-0 flex-1 pb-1.5">
          <div className="flex items-start gap-2">
            <div className="min-w-0 flex-1 leading-tight">
              <Link
                to={`/u/${author.username}`}
                className="block truncate font-semibold hover:underline"
              >
                {author.displayName}
              </Link>
              <span className="block truncate text-sm text-muted">@{author.username}</span>
            </div>
            <Link
              to={href}
              title={fullDate(post.createdAt)}
              className="shrink-0 pt-0.5 text-sm text-muted hover:underline"
            >
              <time dateTime={post.createdAt}>{timeAgo(post.createdAt)}</time>
              {post.editedAt && ' (edited)'}
            </Link>
            <div className="-mt-2 -mr-2">
              <PostMenu post={post} />
            </div>
          </div>
          {post.replyToUsername && !threadLine && (
            <p className="mt-1 text-sm text-muted">
              Replying to{' '}
              <Link to={`/u/${post.replyToUsername}`} className="link">
                @{post.replyToUsername}
              </Link>
            </p>
          )}
          <PostBody post={post} />
          <PostActions post={post} />
        </div>
      </div>
    </article>
  );
}

export function PostBody({ post, large }: { post: Post; large?: boolean }) {
  return (
    <>
      {post.content && (
        <RichText
          content={post.content}
          className={cx('mt-1.5', large ? 'text-[1.3rem] leading-relaxed' : 'text-[1.05rem]')}
        />
      )}
      <PostMedia media={post.media} className="mt-3" />
      {post.quote && <QuotedPost quote={post.quote} />}
    </>
  );
}

export function QuotedPost({ quote }: { quote: Quote }) {
  if (!quote.available || !quote.author) {
    return (
      <p className="mt-3 rounded-lg border border-dashed px-4 py-3 text-sm text-muted">
        The quoted post is not available.
      </p>
    );
  }
  return (
    <div className="mt-3 rounded-lg border bg-surface px-3.5 py-3">
      <Link to={`/post/${quote.id}`} className="flex items-center gap-2 text-sm hover:underline">
        <Avatar user={quote.author} size="sm" className="size-6! text-[0.6rem]!" />
        <span className="truncate font-semibold">{quote.author.displayName}</span>
        <span className="ml-auto shrink-0 text-muted">{timeAgo(quote.createdAt)}</span>
      </Link>
      {quote.content && <RichText content={quote.content} className="mt-1.5" />}
      <PostMedia media={quote.media} className="mt-2" />
    </div>
  );
}

function Tombstone({ post, threadLine }: { post: Post; threadLine?: boolean }) {
  return (
    <div className={cx('px-4 py-3 sm:px-5', !threadLine && 'border-b')}>
      <p className="rounded-lg border border-dashed px-4 py-3 text-sm text-muted">
        This post is not available.{' '}
        {post.replyCount > 0 && !threadLine && 'Its replies are still part of the conversation.'}
      </p>
    </div>
  );
}
