import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { setSession } from '../api/client';
import { AuthProvider } from '../auth/AuthProvider';
import { routes } from '../routes';

/** Renders the real application at a path. */
export function renderApp(path: string, { signedIn = true } = {}) {
  setSession(null);
  if (signedIn) localStorage.setItem('pulsenet.session', '1');
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const router = createMemoryRouter(routes, { initialEntries: [path] });
  render(
    <QueryClientProvider client={client}>
      <AuthProvider>
        <RouterProvider router={router} />
      </AuthProvider>
    </QueryClientProvider>,
  );
  return { user: userEvent.setup(), router, client };
}
