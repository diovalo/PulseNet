import { useInfiniteQuery } from '@tanstack/react-query';
import { Link, useSearchParams } from 'react-router';
import { search } from '../api/endpoints';
import { InfiniteList } from '../components/InfiniteList';
import { EmptyState, Tabs, type TabItem } from '../components/ui';
import { PostList } from '../features/posts/PostList';
import { SearchBox } from '../features/search/SearchBox';
import { UserRow } from '../features/users/UserRow';
import { plural } from '../lib/format';

type Kind = 'posts' | 'people' | 'topics';
const TABS: TabItem<Kind>[] = [
  { value: 'posts', label: 'Posts' },
  { value: 'people', label: 'People' },
  { value: 'topics', label: 'Topics' },
];

export function SearchPage() {
  const [params, setParams] = useSearchParams();
  const q = params.get('q')?.trim() ?? '';
  const type = params.get('type');
  const kind: Kind = type === 'people' || type === 'topics' ? type : 'posts';
  const empty = (
    <EmptyState title={`No ${kind} found for "${q}"`}>
      Check the spelling or try a shorter word.
    </EmptyState>
  );
  return (
    <>
      <header className="sticky top-0 z-10 border-b bg-surface">
        <h1 className="sr-only">Search results for {q}</h1>
        <div className="px-4 pt-3 pb-1 sm:px-5">
          <SearchBox key={q} initial={q} />
        </div>
        <Tabs
          label="Kind of result"
          items={TABS}
          value={kind}
          onChange={(value) => setParams({ q, type: value }, { replace: true })}
        />
      </header>
      {!q ? (
        <EmptyState title="Search PulseNet">
          Look for people, words in posts, or topics. Put quotes around a phrase to find it exactly.
        </EmptyState>
      ) : kind === 'posts' ? (
        <PostList
          key={q}
          queryKey={['search', q]}
          load={(cursor) => search.posts(q, cursor)}
          empty={empty}
        />
      ) : kind === 'people' ? (
        <People q={q} empty={empty} />
      ) : (
        <Topics q={q} empty={empty} />
      )}
    </>
  );
}

function People({ q, empty }: { q: string; empty: React.ReactNode }) {
  const query = useInfiniteQuery({
    queryKey: ['users', 'search', q],
    queryFn: ({ pageParam }) => search.users(q, pageParam),
    initialPageParam: null as string | null,
    getNextPageParam: (last) => last.nextCursor,
  });
  return (
    <InfiniteList
      query={query}
      empty={empty}
      render={(user) => <UserRow key={user.id} user={user} />}
    />
  );
}

function Topics({ q, empty }: { q: string; empty: React.ReactNode }) {
  const query = useInfiniteQuery({
    queryKey: ['topics', q],
    queryFn: async ({ pageParam }) => {
      const page = await search.hashtags(q, pageParam);
      const offset = Number(pageParam ?? 0);
      return { ...page, items: page.items.map((item, i) => ({ ...item, id: offset + i })) };
    },
    initialPageParam: null as string | null,
    getNextPageParam: (last) => last.nextCursor,
  });
  return (
    <InfiniteList
      query={query}
      empty={empty}
      render={({ tag, postCount }) => (
        <Link
          key={tag}
          to={`/tag/${encodeURIComponent(tag)}`}
          className="flex items-baseline justify-between border-b px-4 py-3.5 hover:bg-hover sm:px-5"
        >
          <span className="font-semibold">#{tag}</span>
          <span className="text-sm text-muted">{plural(postCount, 'post')}</span>
        </Link>
      )}
    />
  );
}
