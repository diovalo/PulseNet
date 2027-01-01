import { useInfiniteQuery } from '@tanstack/react-query';
import type { ReactNode } from 'react';
import type { Page, Post } from '../../api/types';
import { InfiniteList } from '../../components/InfiniteList';
import { POSTS } from '../../lib/postCache';
import { PostItem } from './PostItem';

export function PostList({
  queryKey,
  load,
  empty,
}: {
  queryKey: (string | number | boolean)[];
  load: (cursor: string | null) => Promise<Page<Post>>;
  empty: ReactNode;
}) {
  const query = useInfiniteQuery({
    queryKey: [POSTS, ...queryKey],
    queryFn: ({ pageParam }) => load(pageParam),
    initialPageParam: null as string | null,
    getNextPageParam: (last) => last.nextCursor,
  });
  return (
    <InfiniteList
      query={query}
      empty={empty}
      render={(post) => <PostItem key={post.id} post={post} />}
    />
  );
}
