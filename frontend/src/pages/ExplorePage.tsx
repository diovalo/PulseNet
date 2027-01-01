import { posts } from '../api/endpoints';
import { EmptyState } from '../components/ui';
import { PostList } from '../features/posts/PostList';
import { SearchBox } from '../features/search/SearchBox';
import { TrendingTags } from '../layout/Sidebar';

export function ExplorePage() {
  return (
    <>
      <header className="border-b px-4 py-3 sm:px-5">
        <h1 className="sr-only">Explore</h1>
        <SearchBox />
      </header>
      <section aria-labelledby="topics" className="border-b px-4 py-4 sm:px-5">
        <h2 id="topics" className="mb-1.5 text-lg">
          Trending this week
        </h2>
        <TrendingTags limit={8} />
      </section>
      <section aria-labelledby="popular">
        <h2 id="popular" className="border-b px-4 py-3 text-lg sm:px-5">
          Popular posts
        </h2>
        <PostList
          queryKey={['feed', 'trending']}
          load={(cursor) => posts.feed('trending', cursor)}
          empty={
            <EmptyState title="Nothing is trending">Be the first to post this week.</EmptyState>
          }
        />
      </section>
    </>
  );
}
