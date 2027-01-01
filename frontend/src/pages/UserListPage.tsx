import { useInfiniteQuery } from '@tanstack/react-query';
import { useParams } from 'react-router';
import { users } from '../api/endpoints';
import { InfiniteList } from '../components/InfiniteList';
import { EmptyState, PageHeader } from '../components/ui';
import { UserRow } from '../features/users/UserRow';

export function UserListPage({ kind }: { kind: 'followers' | 'following' }) {
  const { username = '' } = useParams();
  const query = useInfiniteQuery({
    queryKey: ['users', kind, username],
    queryFn: ({ pageParam }) => users.list(username, kind, pageParam),
    initialPageParam: null as string | null,
    getNextPageParam: (last) => last.nextCursor,
  });
  return (
    <>
      <PageHeader
        title={kind === 'followers' ? `Followers of @${username}` : `Followed by @${username}`}
        back
      />
      <InfiniteList
        query={query}
        empty={<EmptyState title="Nobody here yet" />}
        render={(user) => <UserRow key={user.id} user={user} />}
      />
    </>
  );
}
