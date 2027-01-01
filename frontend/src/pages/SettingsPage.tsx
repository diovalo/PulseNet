import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useState, type ReactNode } from 'react';
import { useForm } from 'react-hook-form';
import { Link, useNavigate } from 'react-router';
import { z } from 'zod';
import { messageOf, setSession } from '../api/client';
import { auth, notifications, users } from '../api/endpoints';
import type { NotificationPreferences } from '../api/types';
import { useAuth } from '../auth/AuthProvider';
import { Button, Dialog, FormError, PageHeader, TextField } from '../components/ui';
import { UserRow } from '../features/users/UserRow';
import { describeDevice, timeAgo } from '../lib/format';
import { useTheme, type Theme } from '../lib/theme';
import { showToast } from '../lib/toast';

export default function SettingsPage() {
  const { signOut } = useAuth();
  const navigate = useNavigate();
  return (
    <>
      <PageHeader title="Settings" />
      <Section title="Profile" text="Name, biography, pictures and links that everybody can see.">
        <Link
          to="/settings/profile"
          className="inline-flex min-h-10 items-center rounded-md border px-4 font-semibold hover:bg-hover"
        >
          Edit profile
        </Link>
      </Section>
      <Appearance />
      <NotificationSettings />
      <Password />
      <Sessions />
      <BlockedAccounts />
      <Section title="Leave" text="Log out here, or switch your account off for a while.">
        <div className="flex flex-wrap gap-2">
          <Button
            variant="outline"
            onClick={() => void signOut().finally(() => navigate('/login'))}
          >
            Log out
          </Button>
          <Deactivate />
        </div>
      </Section>
    </>
  );
}

function Section({ title, text, children }: { title: string; text?: string; children: ReactNode }) {
  return (
    <section aria-label={title} className="border-b px-4 py-6 sm:px-5">
      <h2 className="text-lg">{title}</h2>
      {text && <p className="mt-0.5 text-muted">{text}</p>}
      <div className="mt-4">{children}</div>
    </section>
  );
}

function Appearance() {
  const [theme, setTheme] = useTheme();
  const options: [Theme, string][] = [
    ['system', 'Same as device'],
    ['light', 'Light'],
    ['dark', 'Dark'],
  ];
  return (
    <Section title="Appearance">
      <div className="flex flex-wrap gap-x-6">
        {options.map(([value, label]) => (
          <label key={value} className="flex min-h-10 cursor-pointer items-center gap-2.5">
            <input
              type="radio"
              name="theme"
              className="size-4 accent-accent"
              checked={theme === value}
              onChange={() => setTheme(value)}
            />
            {label}
          </label>
        ))}
      </div>
    </Section>
  );
}

const PREFERENCES: [keyof NotificationPreferences, string][] = [
  ['follows', 'New followers'],
  ['likes', 'Likes on your posts'],
  ['replies', 'Replies to your posts'],
  ['reposts', 'Reposts and quotes'],
  ['mentions', 'Mentions of your username'],
];

function NotificationSettings() {
  const { data } = useQuery({
    queryKey: ['notification-preferences'],
    queryFn: notifications.preferences,
  });
  return (
    <Section title="Notifications" text="Choose what you want to hear about.">
      {data && <PreferenceList initial={data} />}
    </Section>
  );
}

/** Local state, so that a checkbox reacts within the same event and not after a round trip. */
function PreferenceList({ initial }: { initial: NotificationPreferences }) {
  const client = useQueryClient();
  const [values, setValues] = useState(initial);
  const save = useMutation({
    mutationFn: notifications.savePreferences,
    scope: { id: 'notification-preferences' },
    onSuccess: (stored) => client.setQueryData(['notification-preferences'], stored),
    onError: (error) => {
      setValues(client.getQueryData(['notification-preferences']) ?? initial);
      showToast(messageOf(error), { tone: 'error' });
    },
  });
  return PREFERENCES.map(([name, label]) => (
    <label key={name} className="flex min-h-10 cursor-pointer items-center gap-3">
      <input
        type="checkbox"
        className="size-4.5 accent-accent"
        checked={values[name]}
        onChange={(event) => {
          const next = { ...values, [name]: event.target.checked };
          setValues(next);
          save.mutate(next);
        }}
      />
      {label}
    </label>
  ));
}

const passwordSchema = z.object({
  currentPassword: z.string().min(1, 'Enter your current password'),
  newPassword: z
    .string()
    .min(10, 'Use at least 10 characters')
    .max(72, 'Use at most 72 characters'),
});

function Password() {
  const client = useQueryClient();
  const form = useForm<z.infer<typeof passwordSchema>>({
    resolver: zodResolver(passwordSchema),
    defaultValues: { currentPassword: '', newPassword: '' },
  });
  const change = useMutation({
    mutationFn: auth.changePassword,
    onSuccess: () => {
      form.reset();
      void client.invalidateQueries({ queryKey: ['sessions'] });
      showToast('Password changed. Other devices were logged out.');
    },
  });
  const { errors } = form.formState;
  return (
    <Section title="Password">
      <form
        noValidate
        className="max-w-sm space-y-4"
        onSubmit={form.handleSubmit((values) => change.mutate(values))}
      >
        <TextField
          label="Current password"
          type="password"
          autoComplete="current-password"
          error={errors.currentPassword?.message}
          {...form.register('currentPassword')}
        />
        <TextField
          label="New password"
          type="password"
          autoComplete="new-password"
          error={errors.newPassword?.message}
          {...form.register('newPassword')}
        />
        <FormError error={change.error} />
        <Button type="submit" variant="outline" busy={change.isPending}>
          Change password
        </Button>
      </form>
    </Section>
  );
}

function Sessions() {
  const client = useQueryClient();
  const { data } = useQuery({ queryKey: ['sessions'], queryFn: auth.sessions });
  const revoke = useMutation({
    mutationFn: auth.revokeSession,
    onSuccess: () => {
      void client.invalidateQueries({ queryKey: ['sessions'] });
      showToast('Device logged out');
    },
    onError: (error) => showToast(messageOf(error), { tone: 'error' }),
  });
  return (
    <Section title="Devices" text="Where your account is logged in.">
      <ul className="divide-y">
        {data?.map((session) => (
          <li key={session.id} className="flex items-center justify-between gap-4 py-2.5">
            <div>
              <p className="font-semibold">{describeDevice(session.userAgent)}</p>
              <p className="text-sm text-muted">
                {session.current ? 'This device' : `Last active ${timeAgo(session.lastActiveAt)}`}
                {session.ipAddress && `, ${session.ipAddress}`}
              </p>
            </div>
            {!session.current && (
              <Button
                variant="outline"
                disabled={revoke.isPending}
                onClick={() => revoke.mutate(session.id)}
              >
                Log out
              </Button>
            )}
          </li>
        ))}
      </ul>
    </Section>
  );
}

function BlockedAccounts() {
  const client = useQueryClient();
  const { data } = useQuery({ queryKey: ['users', 'blocked'], queryFn: users.blocked });
  const unblock = useMutation({
    mutationFn: (id: number) => users.block(id, false),
    onSuccess: () => client.invalidateQueries(),
    onError: (error) => showToast(messageOf(error), { tone: 'error' }),
  });
  return (
    <Section title="Blocked accounts">
      {data?.length === 0 && <p className="text-muted">You have not blocked anybody.</p>}
      {data?.map((user) => (
        <UserRow
          key={user.id}
          user={user}
          compact
          action={
            <Button
              variant="outline"
              disabled={unblock.isPending}
              onClick={() => unblock.mutate(user.id)}
              aria-label={`Unblock @${user.username}`}
            >
              Unblock
            </Button>
          }
        />
      ))}
    </Section>
  );
}

function Deactivate() {
  const navigate = useNavigate();
  const [open, setOpen] = useState(false);
  const [password, setPassword] = useState('');
  const deactivate = useMutation({
    mutationFn: () => auth.deactivate(password),
    onSuccess: () => {
      setSession(null);
      void navigate('/login');
    },
  });
  return (
    <>
      <Button variant="danger" onClick={() => setOpen(true)}>
        Deactivate account
      </Button>
      {open && (
        <Dialog title="Deactivate your account?" onClose={() => setOpen(false)}>
          <form
            className="space-y-4"
            onSubmit={(event) => {
              event.preventDefault();
              deactivate.mutate();
            }}
          >
            <p className="text-muted">
              Your profile and posts are hidden, and all devices are logged out. Log in again at any
              time to come back.
            </p>
            <TextField
              label="Password"
              type="password"
              autoComplete="current-password"
              required
              value={password}
              onChange={(event) => setPassword(event.target.value)}
            />
            <FormError error={deactivate.error} />
            <div className="flex justify-end">
              <Button type="submit" variant="danger" busy={deactivate.isPending}>
                Deactivate account
              </Button>
            </div>
          </form>
        </Dialog>
      )}
    </>
  );
}
