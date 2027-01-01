import { posts } from '../api/endpoints';
import { EmptyState, PageHeader } from '../components/ui';
import { PostList } from '../features/posts/PostList';

export function BookmarksPage() {
  return (
    <>
      <PageHeader title="Bookmarks" />
      <p className="border-b px-4 py-2.5 text-sm text-muted sm:px-5">
        Only you can see what you save here.
      </p>
      <PostList
        queryKey={['bookmarks']}
        load={posts.bookmarks}
        empty={
          <EmptyState title="Nothing saved yet">
            Use the bookmark button on a post to find it here later.
          </EmptyState>
        }
      />
    </>
  );
}
