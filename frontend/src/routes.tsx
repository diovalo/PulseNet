import type { ComponentType, ReactNode } from 'react';
import { Navigate, useLocation, type RouteObject } from 'react-router';
import { useAuth } from './auth/AuthProvider';
import { AppShell } from './layout/AppShell';
import { BookmarksPage } from './pages/BookmarksPage';
import { ExplorePage } from './pages/ExplorePage';
import { HashtagPage } from './pages/HashtagPage';
import { HomePage } from './pages/HomePage';
import { NotFoundPage } from './pages/NotFoundPage';
import { NotificationsPage } from './pages/NotificationsPage';
import { PostPage } from './pages/PostPage';
import { ProfilePage } from './pages/ProfilePage';
import { SearchPage } from './pages/SearchPage';
import { UserListPage } from './pages/UserListPage';

/** Guards are a convenience for people; the API enforces the same rules on every request. */
function RequireAuth({ children, admin }: { children: ReactNode; admin?: boolean }) {
  const { user } = useAuth();
  const location = useLocation();
  if (!user) return <Navigate to="/login" replace state={{ from: location.pathname }} />;
  if (admin && !user.roles.includes('ADMIN')) return <NotFoundPage />;
  return children;
}

/** Pages with forms pull in the validation libraries, so they are loaded on demand. */
const guest = (load: () => Promise<{ default: ComponentType }>) => async () => ({
  Component: (await load()).default,
});
const memberOnly =
  (load: () => Promise<{ default: ComponentType }>, admin = false) =>
  async () => {
    const { default: Page } = await load();
    return {
      element: (
        <RequireAuth admin={admin}>
          <Page />
        </RequireAuth>
      ),
    };
  };

const members = (page: ReactNode) => <RequireAuth>{page}</RequireAuth>;

export const routes: RouteObject[] = [
  { path: '/login', lazy: guest(() => import('./pages/LoginPage')) },
  { path: '/register', lazy: guest(() => import('./pages/RegisterPage')) },
  {
    element: <AppShell />,
    children: [
      { index: true, element: members(<HomePage />) },
      { path: 'explore', element: <ExplorePage /> },
      { path: 'search', element: <SearchPage /> },
      { path: 'tag/:tag', element: <HashtagPage /> },
      { path: 'u/:username', element: <ProfilePage /> },
      { path: 'u/:username/followers', element: <UserListPage kind="followers" /> },
      { path: 'u/:username/following', element: <UserListPage kind="following" /> },
      { path: 'post/:id', element: <PostPage /> },
      { path: 'notifications', element: members(<NotificationsPage />) },
      { path: 'bookmarks', element: members(<BookmarksPage />) },
      { path: 'settings', lazy: memberOnly(() => import('./pages/SettingsPage')) },
      { path: 'settings/profile', lazy: memberOnly(() => import('./pages/EditProfilePage')) },
      { path: 'admin', lazy: memberOnly(() => import('./pages/AdminPage'), true) },
      { path: '*', element: <NotFoundPage /> },
    ],
  },
];
