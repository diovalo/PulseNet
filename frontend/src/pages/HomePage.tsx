import { useQuery, useQueryClient, type InfiniteData } from '@tanstack/react-query';
import { RefreshCw } from 'lucide-react';
import { useState } from 'react';
import { Link, useSearchParams } from 'react-router';
import { posts, type FeedKind } from '../api/endpoints';
import type { Page, Post } from '../api/types';
import { Button, cx, EmptyState, PageHeader, Tabs, type TabItem } from '../components/ui';
import { Composer } from '../features/posts/Composer';
import { PostList } from '../features/posts/PostList';
import { POSTS } from '../lib/postCache';

const TABS: TabItem<FeedKind>[] = [
  { value: 'following', label: 'Following' },
  { value: 'discover', label: 'Discover' },
  { value: 'latest', label: 'Latest' },
  { value: 'trending', label: 'Trending' },
];
const CHECK_INTERVAL_MS = 45_000;

const isFeed = (value: string | null): value is FeedKind => TABS.some((tab) => tab.value === value);

export function HomePage() {
  const client = useQueryClient();
  const [params, setParams] = useSearchParams();
  const requested = params.get('feed');
  const feed: FeedKind = isFeed(requested) ? requested : 'following';
  const [refreshing, setRefreshing] = useState(false);
  const key = [POSTS, 'feed', feed];

  /** Asks only for the newest entry, so that new posts can be offered without moving the page. */
  const newest = useQuery({
    queryKey: ['newest', feed],
    queryFn: () => posts.feed(feed, null, 1),
    refetchInterval: CHECK_INTERVAL_MS,
    enabled: feed !== 'trending',
  });
  const shown = client.getQueryData<InfiniteData<Page<Post>>>(key);
  const newestId = newest.data?.items[0]?.id;
  const loadedIds = shown?.pages.flatMap((page) => page.items.map((item) => item.id));
  const hasNew =
    !!newestId &&
    !!loadedIds &&
    !loadedIds.includes(newestId) &&
    newest.dataUpdatedAt > (client.getQueryState(key)?.dataUpdatedAt ?? 0);

  const refresh = async () => {
    setRefreshing(true);
    window.scrollTo({ top: 0 });
    await client.resetQueries({ queryKey: key });
    setRefreshing(false);
  };

  return (
    <>
      <PageHeader title="Home">
        <div className="flex items-center justify-between">
          <Tabs
            label="Choose a feed"
            items={TABS}
            value={feed}
            onChange={(value) => setParams(value === 'following' ? {} : { feed: value })}
          />
          <button
            type="button"
            aria-label="Refresh feed"
            onClick={() => void refresh()}
            className="mr-2 grid size-10 shrink-0 place-items-center rounded-md text-muted hover:bg-hover hover:text-ink sm:mr-3"
          >
            <RefreshCw aria-hidden className={cx('size-[1.15rem]', refreshing && 'animate-spin')} />
          </button>
        </div>
      </PageHeader>
      <div className="hidden border-b px-5 py-4 sm:block">
        <Composer mode={{ kind: 'post' }} />
      </div>
      {hasNew && (
        <div className="border-b">
          <Button
            variant="quiet"
            className="w-full rounded-none text-accent-text"
            onClick={() => void refresh()}
          >
            Show new posts
          </Button>
        </div>
      )}
      <PostList
        key={feed}
        queryKey={['feed', feed]}
        load={(cursor) => posts.feed(feed, cursor)}
        empty={
          feed === 'following' ? (
            <EmptyState title="Your feed starts with the people you follow">
              Find someone interesting in{' '}
              <Link to="/?feed=discover" className="font-semibold link">
                Discover
              </Link>{' '}
              or write the first post yourself.
            </EmptyState>
          ) : (
            <EmptyState title="Nothing here yet">New posts will appear here.</EmptyState>
          )
        }
      />
    </>
  );
}
