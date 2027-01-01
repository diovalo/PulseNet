import { useMutation, useQueryClient, type InfiniteData } from '@tanstack/react-query';
import { useNavigate } from 'react-router';
import { messageOf } from '../../api/client';
import { users } from '../../api/endpoints';
import type { Page, Profile, UserSummary } from '../../api/types';
import { useAuth } from '../../auth/AuthProvider';
import { Button } from '../../components/ui';
import { showToast } from '../../lib/toast';

type UserLists = UserSummary[] | InfiniteData<Page<UserSummary>> | undefined;

export function FollowButton({
  id,
  username,
  following,
}: {
  id: number;
  username: string;
  following: boolean;
}) {
  const { user } = useAuth();
  const navigate = useNavigate();
  const client = useQueryClient();

  const apply = (next: boolean) => {
    const patch = (item: UserSummary) => (item.id === id ? { ...item, following: next } : item);
    client.setQueriesData<UserLists>({ queryKey: ['users'] }, (data) =>
      !data
        ? data
        : Array.isArray(data)
          ? data.map(patch)
          : { ...data, pages: data.pages.map((p) => ({ ...p, items: p.items.map(patch) })) },
    );
    client.setQueryData<Profile>(['profile', username], (profile) =>
      profile?.viewer && profile.viewer.following !== next
        ? {
            ...profile,
            followerCount: profile.followerCount + (next ? 1 : -1),
            viewer: { ...profile.viewer, following: next },
          }
        : profile,
    );
  };

  const follow = useMutation({
    mutationFn: (next: boolean) => users.follow(id, next),
    onMutate: apply,
    onSuccess: () => {
      // The feed depends on who is followed; it reloads when it is opened next.
      void client.invalidateQueries({ queryKey: ['posts', 'feed'], refetchType: 'none' });
      void client.invalidateQueries({ queryKey: ['profile'] });
    },
    onError: (error, next) => {
      apply(!next);
      showToast(messageOf(error), { tone: 'error' });
    },
  });

  if (user?.id === id) return null;
  return (
    <Button
      variant={following ? 'outline' : 'soft'}
      className="min-h-9 px-3.5"
      aria-label={following ? `Following @${username}. Unfollow` : `Follow @${username}`}
      onClick={() => (user ? follow.mutate(!following) : void navigate('/login'))}
    >
      {following ? 'Following' : 'Follow'}
    </Button>
  );
}
