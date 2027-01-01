import { useMutation, useQueryClient } from '@tanstack/react-query';
import { useLocation, useNavigate } from 'react-router';
import { messageOf } from '../../api/client';
import { posts } from '../../api/endpoints';
import type { Post } from '../../api/types';
import { useAuth } from '../../auth/AuthProvider';
import { dropPosts, patchPost, POSTS } from '../../lib/postCache';
import { showToast } from '../../lib/toast';

type Toggle = 'like' | 'repost' | 'bookmark';

const CHANGE: Record<Toggle, (post: Post, on: boolean) => Partial<Post>> = {
  like: (post, on) => ({ liked: on, likeCount: post.likeCount + (on ? 1 : -1) }),
  repost: (post, on) => ({ reposted: on, repostCount: post.repostCount + (on ? 1 : -1) }),
  bookmark: (_, on) => ({ bookmarked: on }),
};

/** Optimistic toggles: shown at once, corrected by the server's numbers, undone on failure. */
export function usePostActions(post: Post) {
  const client = useQueryClient();
  const navigate = useNavigate();
  const location = useLocation();
  const { user } = useAuth();

  const toggle = useMutation({
    mutationFn: async ({ kind, on }: { kind: Toggle; on: boolean }) => {
      if (kind === 'bookmark') return void (await posts.bookmark(post.id, on));
      return kind === 'like' ? posts.like(post.id, on) : posts.repost(post.id, on);
    },
    scope: { id: `post-${post.id}` }, // Quick double clicks are sent one after the other.
    onMutate: ({ kind, on }) => patchPost(client, post.id, (p) => CHANGE[kind](p, on)),
    onSuccess: (engagement, { kind }) => {
      if (engagement) {
        const { likeCount, repostCount } = engagement;
        patchPost(client, post.id, () => ({ likeCount, repostCount }));
      }
      if (kind === 'bookmark') {
        void client.invalidateQueries({ queryKey: [POSTS, 'bookmarks'], refetchType: 'none' });
      }
    },
    onError: (error, { kind, on }) => {
      patchPost(client, post.id, (p) => CHANGE[kind](p, !on));
      showToast(messageOf(error), { tone: 'error' });
    },
  });

  const remove = useMutation({
    mutationFn: () => posts.remove(post.id),
    onSuccess: () => {
      dropPosts(client, (p) => p.id === post.id);
      if (post.parentId) {
        patchPost(client, post.parentId, (p) => ({ replyCount: Math.max(0, p.replyCount - 1) }));
      }
      void client.invalidateQueries({ queryKey: ['profile'] });
      showToast('Post deleted');
      if (location.pathname === `/post/${post.id}`) {
        void navigate(post.parentId ? `/post/${post.parentId}` : '/', { replace: true });
      }
    },
    onError: (error) => showToast(messageOf(error), { tone: 'error' }),
  });

  return {
    toggle: (kind: Toggle, on: boolean) => {
      if (user) toggle.mutate({ kind, on });
      else void navigate('/login', { state: { from: location.pathname } });
    },
    remove,
  };
}
