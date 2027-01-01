import { QueryClient, type InfiniteData } from '@tanstack/react-query';
import { describe, expect, it } from 'vitest';
import type { Page, Post } from '../api/types';
import { page, post } from '../test/server';
import { dropPosts, patchPost, uniqueItems } from './postCache';

function filledClient() {
  const client = new QueryClient();
  client.setQueryData(['posts', 'feed', 'latest'], {
    pages: [page([post(3), post(2)]), page([post(1)])],
    pageParams: [null, '2'],
  });
  client.setQueryData(['posts', 'detail', 2], post(2));
  client.setQueryData(['posts', 'thread', 9], [post(1), post(2)]);
  client.setQueryData(['profile', 'lena'], { id: 2, likeCount: 0 });
  return client;
}

describe('postCache', () => {
  it('patches a post in every place it is shown', () => {
    const client = filledClient();
    patchPost(client, 2, (p) => ({ likeCount: p.likeCount + 1 }));
    const feed = client.getQueryData<InfiniteData<Page<Post>>>(['posts', 'feed', 'latest'])!;
    expect(feed.pages[0]!.items[1]!.likeCount).toBe(4);
    expect(client.getQueryData<Post>(['posts', 'detail', 2])!.likeCount).toBe(4);
    expect(client.getQueryData<Post[]>(['posts', 'thread', 9])![1]!.likeCount).toBe(4);
    expect(client.getQueryData(['profile', 'lena'])).toEqual({ id: 2, likeCount: 0 });
  });

  it('keeps unrelated data referentially equal, so nothing else renders again', () => {
    const client = filledClient();
    const before = client.getQueryData(['posts', 'feed', 'latest']);
    patchPost(client, 99, () => ({ liked: true }));
    expect(client.getQueryData(['posts', 'feed', 'latest'])).toBe(before);
  });

  it('drops posts from lists', () => {
    const client = filledClient();
    dropPosts(client, (p) => p.id === 2);
    const feed = client.getQueryData<InfiniteData<Page<Post>>>(['posts', 'feed', 'latest']);
    expect(uniqueItems(feed).map((p) => p.id)).toEqual([3, 1]);
  });

  it('removes repeats that appear when a feed moves between two requests', () => {
    const data = { pages: [page([post(3), post(2)]), page([post(2), post(1)])], pageParams: [] };
    expect(uniqueItems(data).map((p) => p.id)).toEqual([3, 2, 1]);
  });
});
