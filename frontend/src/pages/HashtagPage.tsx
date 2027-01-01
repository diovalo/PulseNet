import { useParams } from 'react-router';
import { posts } from '../api/endpoints';
import { EmptyState, PageHeader } from '../components/ui';
import { PostList } from '../features/posts/PostList';

export function HashtagPage() {
  const { tag = '' } = useParams();
  return (
    <>
      <PageHeader title={`#${tag}`} back />
      <PostList
        key={tag}
        queryKey={['tag', tag]}
        load={(cursor) => posts.byHashtag(tag, cursor)}
        empty={
          <EmptyState title={`No posts with #${tag}`}>
            Use the hashtag in a post to start the topic.
          </EmptyState>
        }
      />
    </>
  );
}
