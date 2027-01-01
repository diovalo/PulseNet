import { useQuery } from '@tanstack/react-query';
import { Link, useLocation, useParams } from 'react-router';
import { ApiError } from '../api/client';
import { posts } from '../api/endpoints';
import type { Post } from '../api/types';
import { useAuth } from '../auth/AuthProvider';
import { Avatar } from '../components/Avatar';
import { EmptyState, ErrorState, PageHeader, Skeleton } from '../components/ui';
import { Composer } from '../features/posts/Composer';
import { PostActions } from '../features/posts/PostActions';
import { PostBody, PostItem } from '../features/posts/PostItem';
import { PostList } from '../features/posts/PostList';
import { PostMenu } from '../features/posts/PostMenu';
import { fullDate } from '../lib/format';
import { POSTS } from '../lib/postCache';

export function PostPage() {
  const id = Number(useParams().id);
  const { user } = useAuth();
  const location = useLocation();
  const post = useQuery({
    queryKey: [POSTS, 'detail', id],
    queryFn: () => posts.get(id),
    enabled: Number.isInteger(id),
  });
  const thread = useQuery({
    queryKey: [POSTS, 'thread', id],
    queryFn: () => posts.thread(id),
    enabled: !!post.data?.parentId,
  });

  const missing =
    !Number.isInteger(id) || (post.error instanceof ApiError && post.error.status === 404);
  return (
    <>
      <PageHeader title={post.data?.parentId ? 'Conversation' : 'Post'} back />
      {missing ? (
        <EmptyState title="This post does not exist">
          It may have been deleted, or the link is incomplete.
        </EmptyState>
      ) : post.isPending ? (
        <Skeleton rows={2} />
      ) : post.isError ? (
        <ErrorState error={post.error} onRetry={() => void post.refetch()} />
      ) : (
        <>
          {thread.data?.map((ancestor) => (
            <PostItem key={ancestor.id} post={ancestor} threadLine />
          ))}
          <FocusedPost post={post.data} />
          {user ? (
            <div className="border-b px-4 py-4 sm:px-5">
              <Composer
                key={id}
                mode={{ kind: 'reply', parentId: id }}
                autoFocus={location.state?.reply === true}
              />
            </div>
          ) : (
            <p className="border-b px-5 py-4 text-muted">
              <Link to="/login" state={{ from: location.pathname }} className="font-semibold link">
                Log in
              </Link>{' '}
              to join the conversation.
            </p>
          )}
          <h2 className="sr-only">Replies</h2>
          <PostList
            key={id}
            queryKey={['replies', id]}
            load={(cursor) => posts.replies(id, cursor)}
            empty={<EmptyState title="No replies yet">Write the first one.</EmptyState>}
          />
        </>
      )}
    </>
  );
}

function FocusedPost({ post }: { post: Post }) {
  if (!post.author) return null;
  const { author } = post;
  return (
    <article aria-label={`Post by ${author.displayName}`} className="border-b px-4 pt-4 sm:px-5">
      <div className="flex items-center gap-3">
        <Link to={`/u/${author.username}`} tabIndex={-1} aria-hidden>
          <Avatar user={author} />
        </Link>
        <div className="min-w-0 flex-1 leading-tight">
          <Link
            to={`/u/${author.username}`}
            className="block truncate font-semibold hover:underline"
          >
            {author.displayName}
          </Link>
          <span className="text-sm text-muted">@{author.username}</span>
        </div>
        <PostMenu post={post} />
      </div>
      {post.replyToUsername && (
        <p className="mt-3 text-sm text-muted">
          Replying to{' '}
          <Link to={`/u/${post.replyToUsername}`} className="link">
            @{post.replyToUsername}
          </Link>
        </p>
      )}
      <PostBody post={post} large />
      <p className="mt-3 text-sm text-muted">
        <time dateTime={post.createdAt}>{fullDate(post.createdAt)}</time>
        {post.editedAt && `, edited ${fullDate(post.editedAt)}`}
      </p>
      <div className="mt-2 border-t py-1">
        <PostActions post={post} />
      </div>
    </article>
  );
}
