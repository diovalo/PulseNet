import { useQuery } from '@tanstack/react-query';
import {
  Bell,
  Bookmark,
  Compass,
  House,
  LogOut,
  PenLine,
  Settings,
  Shield,
  User,
  type LucideIcon,
} from 'lucide-react';
import { useEffect } from 'react';
import { Link, NavLink, Outlet, ScrollRestoration, useNavigate } from 'react-router';
import { notifications } from '../api/endpoints';
import { useAuth } from '../auth/AuthProvider';
import { Avatar } from '../components/Avatar';
import { Logo } from '../components/Logo';
import { Toaster } from '../components/Toaster';
import { Button, cx } from '../components/ui';
import { ComposeProvider, useCompose } from '../features/posts/ComposeProvider';
import { formatCount } from '../lib/format';
import { useLiveNotifications } from '../realtime/useLiveNotifications';
import { Sidebar } from './Sidebar';

interface NavItem {
  to: string;
  label: string;
  icon: LucideIcon;
  badge?: number;
  /** Shown in the bottom bar on phones. */
  mobile?: boolean;
}

export function AppShell() {
  const { loading } = useAuth();
  if (loading) {
    return (
      <div role="status" aria-label="Loading PulseNet" className="grid h-dvh place-items-center">
        <Logo beatKey={1} />
      </div>
    );
  }
  return (
    <ComposeProvider>
      <Shell />
      <Toaster />
      <ScrollRestoration getKey={(location) => location.key} />
    </ComposeProvider>
  );
}

function Shell() {
  const { user, signOut } = useAuth();
  const { openPost } = useCompose();
  const navigate = useNavigate();
  useLiveNotifications(user?.id);

  const { data: unread } = useQuery({
    queryKey: ['unread'],
    queryFn: notifications.unread,
    enabled: !!user,
    refetchInterval: 120_000, // Safety net in case WebSockets are blocked on this network.
  });
  const count = unread?.count ?? 0;

  useEffect(() => {
    document.title = count > 0 ? `(${formatCount(count)}) PulseNet` : 'PulseNet';
  }, [count]);

  const items: NavItem[] = user
    ? [
        { to: '/', label: 'Home', icon: House, mobile: true },
        { to: '/explore', label: 'Explore', icon: Compass, mobile: true },
        { to: '/notifications', label: 'Notifications', icon: Bell, badge: count, mobile: true },
        { to: '/bookmarks', label: 'Bookmarks', icon: Bookmark },
        { to: `/u/${user.username}`, label: 'Profile', icon: User, mobile: true },
        { to: '/settings', label: 'Settings', icon: Settings },
        ...(user.roles.includes('ADMIN') ? [{ to: '/admin', label: 'Admin', icon: Shield }] : []),
      ]
    : [{ to: '/explore', label: 'Explore', icon: Compass, mobile: true }];

  return (
    <div className="mx-auto flex max-w-[1240px] justify-center">
      <a
        href="#main"
        className="sr-only z-50 rounded-md bg-accent px-4 py-2 text-white focus:not-sr-only focus:fixed focus:top-2 focus:left-2"
      >
        Skip to content
      </a>

      <div className="sticky top-0 hidden h-dvh shrink-0 flex-col overflow-y-auto px-3 py-4 md:flex lg:w-60">
        <Link to={user ? '/' : '/explore'} aria-label="PulseNet home" className="mb-5 px-2.5">
          <span className="lg:hidden">
            <Logo beatKey={count} wordmark={false} />
          </span>
          <span className="hidden lg:inline">
            <Logo beatKey={count} />
          </span>
        </Link>
        <nav aria-label="Main">
          <ul className="space-y-0.5">
            {items.map((item) => (
              <li key={item.label}>
                <SideLink {...item} />
              </li>
            ))}
          </ul>
        </nav>
        {user ? (
          <>
            <Button className="mt-5 lg:w-full" onClick={openPost} aria-label="Create post">
              <PenLine aria-hidden className="size-5" />
              <span className="hidden lg:inline">Create post</span>
            </Button>
            <div className="mt-auto flex flex-col items-center gap-2 pt-6 lg:flex-row">
              <Link
                to={`/u/${user.username}`}
                className="flex min-w-0 flex-1 items-center gap-2.5 rounded-md p-1.5 hover:bg-surface"
              >
                <Avatar user={user} size="sm" className="size-9!" />
                <span className="hidden min-w-0 leading-tight lg:block">
                  <span className="block truncate text-[0.95rem] font-semibold">
                    {user.displayName}
                  </span>
                  <span className="block truncate text-sm text-muted">@{user.username}</span>
                </span>
              </Link>
              <button
                type="button"
                aria-label="Log out"
                title="Log out"
                onClick={() => void signOut().finally(() => navigate('/login'))}
                className="grid size-10 shrink-0 place-items-center rounded-md text-muted hover:bg-surface hover:text-ink"
              >
                <LogOut aria-hidden className="size-5" />
              </button>
            </div>
          </>
        ) : (
          <Link
            to="/login"
            className="mt-5 grid min-h-10 place-items-center rounded-md bg-accent px-4 font-semibold text-white"
          >
            Log in
          </Link>
        )}
      </div>

      <main
        id="main"
        tabIndex={-1}
        className="min-h-dvh w-full max-w-[640px] min-w-0 bg-surface pb-20 outline-none sm:border-x md:pb-0"
      >
        <Outlet />
      </main>

      <Sidebar />

      <nav
        aria-label="Main, mobile"
        className="fixed inset-x-0 bottom-0 z-20 border-t bg-surface pb-[env(safe-area-inset-bottom)] md:hidden"
      >
        <ul className="flex">
          {items
            .filter((item) => item.mobile)
            .map((item) => (
              <li key={item.label} className="flex-1">
                <BottomLink {...item} />
              </li>
            ))}
          {!user && (
            <li className="flex-1">
              <BottomLink to="/login" label="Log in" icon={User} />
            </li>
          )}
        </ul>
      </nav>
      {user && (
        <button
          type="button"
          aria-label="Create post"
          onClick={openPost}
          className="fixed right-4 bottom-[calc(4.75rem+env(safe-area-inset-bottom))] z-20 grid size-14 place-items-center rounded-2xl bg-accent text-white shadow-lg md:hidden"
        >
          <PenLine aria-hidden className="size-6" />
        </button>
      )}
    </div>
  );
}

const badgeLabel = (label: string, badge?: number) => (badge ? `${label}, ${badge} unread` : label);

function Badge({ count }: { count?: number }) {
  return count ? (
    <span className="absolute -top-1.5 left-3 min-w-4.5 rounded-full whitespace-nowrap bg-like px-1 text-center text-[0.7rem] leading-4.5 font-bold text-surface tabular-nums">
      {count > 99 ? '99+' : count}
    </span>
  ) : null;
}

function SideLink({ to, label, icon: Icon, badge }: NavItem) {
  return (
    <NavLink
      to={to}
      end={to === '/'}
      aria-label={badgeLabel(label, badge)}
      className={({ isActive }) =>
        cx(
          'flex min-h-11 items-center gap-3.5 rounded-md px-3 text-[1.05rem] transition-colors',
          isActive ? 'bg-surface font-semibold text-accent-text' : 'hover:bg-surface',
        )
      }
    >
      <span className="relative">
        <Icon aria-hidden className="size-[1.4rem]" />
        <Badge count={badge} />
      </span>
      <span className="hidden lg:inline">{label}</span>
    </NavLink>
  );
}

function BottomLink({ to, label, icon: Icon, badge }: NavItem) {
  return (
    <NavLink
      to={to}
      end={to === '/'}
      aria-label={badgeLabel(label, badge)}
      className={({ isActive }) =>
        cx(
          'flex h-14 flex-col items-center justify-center gap-0.5 text-xs font-medium',
          isActive ? 'text-accent-text' : 'text-muted',
        )
      }
    >
      <span className="relative">
        <Icon aria-hidden className="size-[1.4rem]" />
        <Badge count={badge} />
      </span>
      {label}
    </NavLink>
  );
}
