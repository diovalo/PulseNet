import type { InfiniteData, UseInfiniteQueryResult } from '@tanstack/react-query';
import { useEffect, useRef, type ReactNode } from 'react';
import type { Page } from '../api/types';
import { uniqueItems } from '../lib/postCache';
import { Button, ErrorState, Skeleton } from './ui';

/** Loads the next page shortly before the end comes into view; the button is the fallback. */
export function InfiniteList<T extends { id: number }>({
  query,
  render,
  empty,
}: {
  query: UseInfiniteQueryResult<InfiniteData<Page<T>>>;
  render: (item: T) => ReactNode;
  empty: ReactNode;
}) {
  const { hasNextPage, isFetchingNextPage, fetchNextPage, isFetchNextPageError } = query;
  const sentinel = useRef<HTMLDivElement>(null);

  useEffect(() => {
    const target = sentinel.current;
    if (!target || !hasNextPage || isFetchingNextPage || isFetchNextPageError) return;
    const observer = new IntersectionObserver(
      ([entry]) => entry?.isIntersecting && void fetchNextPage(),
      { rootMargin: '600px' },
    );
    observer.observe(target);
    return () => observer.disconnect();
  }, [hasNextPage, isFetchingNextPage, isFetchNextPageError, fetchNextPage]);

  if (query.isPending) return <Skeleton />;
  if (query.isError && !query.data) {
    return <ErrorState error={query.error} onRetry={() => void query.refetch()} />;
  }
  const items = uniqueItems(query.data);
  if (items.length === 0 && !hasNextPage) return <>{empty}</>;
  return (
    <>
      {items.map(render)}
      {hasNextPage && (
        <div ref={sentinel} className="grid place-items-center py-6">
          <Button variant="outline" busy={isFetchingNextPage} onClick={() => void fetchNextPage()}>
            {isFetchNextPageError ? 'Loading failed. Try again' : 'Load more'}
          </Button>
        </div>
      )}
    </>
  );
}
