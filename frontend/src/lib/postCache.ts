import type { InfiniteData, QueryClient } from '@tanstack/react-query';
import type { Page, Post } from '../api/types';

/** Every query that holds posts starts with this key, so one change reaches all of them. */
export const POSTS = 'posts';

type PostData = Post | Post[] | InfiniteData<Page<Post>> | undefined;

function mapPosts(data: PostData, change: (post: Post) => Post | null): PostData {
  if (!data) return data;
  const mapList = (items: Post[]) => {
    let changed = false;
    const next = items.flatMap((item) => {
      const result = change(item);
      if (result !== item) changed = true;
      return result ? [result] : [];
    });
    return changed ? next : items;
  };
  if (Array.isArray(data)) return mapList(data);
  if ('pages' in data) {
    const pages = data.pages.map((page) => {
      const items = mapList(page.items);
      return items === page.items ? page : { ...page, items };
    });
    return pages.some((page, i) => page !== data.pages[i]) ? { ...data, pages } : data;
  }
  return change(data) ?? data;
}

/** Applies a change to one post wherever it is currently shown. */
export function patchPost(client: QueryClient, id: number, patch: (post: Post) => Partial<Post>) {
  client.setQueriesData<PostData>({ queryKey: [POSTS] }, (data) =>
    mapPosts(data, (post) => (post.id === id ? { ...post, ...patch(post) } : post)),
  );
}

/** Removes posts from all lists. A detail page that shows one keeps its data and navigates away. */
export function dropPosts(client: QueryClient, matches: (post: Post) => boolean) {
  client.setQueriesData<PostData>({ queryKey: [POSTS] }, (data) =>
    mapPosts(data, (post) => (matches(post) ? null : post)),
  );
}

/** Flattens pages and removes repeats that appear when new posts shift a feed between requests. */
export function uniqueItems<T extends { id: number }>(
  data: InfiniteData<Page<T>> | undefined,
): T[] {
  const seen = new Set<number>();
  return (data?.pages ?? [])
    .flatMap((page) => page.items)
    .filter((item) => !seen.has(item.id) && seen.add(item.id));
}
