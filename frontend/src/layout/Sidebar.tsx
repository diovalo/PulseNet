import { useQuery } from '@tanstack/react-query';
import { Link, useLocation } from 'react-router';
import { search, users } from '../api/endpoints';
import { useAuth } from '../auth/AuthProvider';
import { SearchBox } from '../features/search/SearchBox';
import { UserRow } from '../features/users/UserRow';
import { plural } from '../lib/format';

export function Sidebar() {
  const { user } = useAuth();
  const { pathname } = useLocation();
  // Explore and search bring their own search box and topics.
  const hasOwnSearch = pathname === '/explore' || pathname === '/search';
  return (
    <aside
      aria-label="Search and suggestions"
      className="sticky top-0 hidden h-dvh w-[340px] shrink-0 space-y-8 overflow-y-auto px-6 py-3 xl:block"
    >
      {!hasOwnSearch && (
        <>
          <SearchBox />
          <section aria-labelledby="trending-title">
            <h2 id="trending-title" className="mb-1.5 text-lg">
              Trending this week
            </h2>
            <TrendingTags limit={6} />
          </section>
        </>
      )}
      {user && <Suggestions />}
      <p className="text-sm text-muted">
        PulseNet is a portfolio project. Demo accounts and their posts are fictional.{' '}
        <a href="/api/v1/docs" className="link">
          API documentation
        </a>
      </p>
    </aside>
  );
}

export function TrendingTags({ limit }: { limit: number }) {
  const { data } = useQuery({
    queryKey: ['trending-tags', limit],
    queryFn: () => search.trending(limit),
    staleTime: 120_000,
  });
  if (data?.length === 0) return <p className="text-muted">No topics yet.</p>;
  return (
    <ul>
      {data?.map(({ tag, authorCount }) => (
        <li key={tag}>
          <Link
            to={`/tag/${encodeURIComponent(tag)}`}
            className="group flex items-baseline justify-between gap-3 py-1.5"
          >
            <span className="truncate font-semibold group-hover:underline">#{tag}</span>
            <span className="shrink-0 text-sm text-muted">
              {plural(authorCount, 'person', 'people')}
            </span>
          </Link>
        </li>
      ))}
    </ul>
  );
}

function Suggestions() {
  const { data } = useQuery({
    queryKey: ['users', 'suggestions'],
    queryFn: () => users.suggestions(4),
    staleTime: 300_000,
  });
  if (!data?.length) return null;
  return (
    <section aria-labelledby="suggestions-title">
      <h2 id="suggestions-title" className="mb-1.5 text-lg">
        People to follow
      </h2>
      {data.map((person) => (
        <UserRow key={person.id} user={person} compact />
      ))}
    </section>
  );
}
