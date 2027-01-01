import { Link } from 'react-router';
import { EmptyState, PageHeader } from '../components/ui';

export function NotFoundPage() {
  return (
    <>
      <PageHeader title="Page not found" back />
      <EmptyState title="There is nothing at this address">
        <Link to="/explore" className="font-semibold link">
          Go to Explore
        </Link>
      </EmptyState>
    </>
  );
}
