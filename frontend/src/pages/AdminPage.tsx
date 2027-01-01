import { useInfiniteQuery, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useDeferredValue, useState } from 'react';
import { Link, useSearchParams } from 'react-router';
import { admin } from '../api/endpoints';
import type { AdminUser, AuditEntry, Decision, Report, ReportStatus } from '../api/types';
import { InfiniteList } from '../components/InfiniteList';
import {
  Button,
  cx,
  Dialog,
  EmptyState,
  ErrorState,
  FormError,
  PageHeader,
  Skeleton,
  Tabs,
  TextAreaField,
  type TabItem,
} from '../components/ui';
import { formatCount, fullDate, timeAgo } from '../lib/format';
import { showToast } from '../lib/toast';

type Tab = 'reports' | 'users' | 'history' | 'statistics';
const TABS: TabItem<Tab>[] = [
  { value: 'reports', label: 'Reports' },
  { value: 'users', label: 'Users' },
  { value: 'history', label: 'History' },
  { value: 'statistics', label: 'Statistics' },
];

export default function AdminPage() {
  const [params, setParams] = useSearchParams();
  const tab = TABS.find((item) => item.value === params.get('tab'))?.value ?? 'reports';
  return (
    <>
      <PageHeader title="Admin">
        <Tabs
          label="Admin area"
          items={TABS}
          value={tab}
          onChange={(value) => setParams({ tab: value }, { replace: true })}
        />
      </PageHeader>
      {tab === 'reports' && <Reports />}
      {tab === 'users' && <Users />}
      {tab === 'history' && <History />}
      {tab === 'statistics' && <Statistics />}
    </>
  );
}

const DECISIONS: Record<Decision, { action: string; explain: string }> = {
  DISMISS: { action: 'Dismiss report', explain: 'The content stays online.' },
  REMOVE_POST: {
    action: 'Remove post',
    explain: 'The post disappears everywhere. All open reports about it are closed.',
  },
  SUSPEND_USER: {
    action: 'Suspend account',
    explain: 'The account is logged out and hidden until it is reinstated.',
  },
};

/** Every decision asks for a note, because it ends up in the permanent history. */
function NoteDialog({
  title,
  explain,
  action,
  run,
  onClose,
}: {
  title: string;
  explain: string;
  action: string;
  run: (note: string) => Promise<void>;
  onClose: () => void;
}) {
  const client = useQueryClient();
  const [note, setNote] = useState('');
  const mutation = useMutation({
    mutationFn: () => run(note),
    onSuccess: () => {
      void client.invalidateQueries({ queryKey: ['admin'] });
      void client.invalidateQueries({ queryKey: ['posts'], refetchType: 'none' });
      showToast(`Done: ${action.toLowerCase()}`);
      onClose();
    },
  });
  return (
    <Dialog title={title} onClose={onClose}>
      <form
        className="space-y-4"
        onSubmit={(event) => {
          event.preventDefault();
          mutation.mutate();
        }}
      >
        <p className="text-muted">{explain}</p>
        <TextAreaField
          label="Note for the history"
          rows={3}
          maxLength={500}
          value={note}
          onChange={(event) => setNote(event.target.value)}
        />
        <FormError error={mutation.error} />
        <div className="flex justify-end">
          <Button type="submit" busy={mutation.isPending}>
            {action}
          </Button>
        </div>
      </form>
    </Dialog>
  );
}

const SELECT = 'h-10 rounded-md border bg-surface px-3';

function Reports() {
  const [status, setStatus] = useState<ReportStatus>('OPEN');
  const [choice, setChoice] = useState<{ report: Report; decision: Decision } | null>(null);
  const query = useInfiniteQuery({
    queryKey: ['admin', 'reports', status],
    queryFn: ({ pageParam }) => admin.reports(status, pageParam),
    initialPageParam: null as string | null,
    getNextPageParam: (last) => last.nextCursor,
  });
  return (
    <>
      <div className="border-b px-4 py-3 sm:px-5">
        <select
          aria-label="Status of the reports"
          className={SELECT}
          value={status}
          onChange={(event) => setStatus(event.target.value as ReportStatus)}
        >
          <option value="OPEN">Open</option>
          <option value="ACTIONED">Acted on</option>
          <option value="DISMISSED">Dismissed</option>
        </select>
      </div>
      <InfiniteList
        query={query}
        empty={<EmptyState title="No reports">The queue is empty.</EmptyState>}
        render={(report) => (
          <article
            key={report.id}
            aria-label={`Report ${report.id}`}
            className="border-b px-4 py-4 sm:px-5"
          >
            <div className="flex justify-between gap-4">
              <h2 className="text-base">
                {titleCase(report.reason)} reported by @{report.reporter}
              </h2>
              <time dateTime={report.createdAt} className="shrink-0 text-sm text-muted">
                {timeAgo(report.createdAt)}
              </time>
            </div>
            {report.details && <p className="mt-1">{report.details}</p>}
            <div className="mt-3 rounded-lg bg-canvas px-3.5 py-3">
              <Link to={`/u/${report.reportedUser}`} className="font-semibold hover:underline">
                @{report.reportedUser}
              </Link>
              <p className="mt-0.5">{report.postContent ?? 'The account itself was reported.'}</p>
              {report.postDeleted && <p className="mt-1 text-sm text-muted">Already removed</p>}
            </div>
            {report.status === 'OPEN' ? (
              <div className="mt-3 flex flex-wrap gap-2">
                {(['DISMISS', 'REMOVE_POST', 'SUSPEND_USER'] as const)
                  .filter((d) => d !== 'REMOVE_POST' || (report.postId && !report.postDeleted))
                  .map((decision) => (
                    <Button
                      key={decision}
                      variant={decision === 'DISMISS' ? 'outline' : 'danger'}
                      onClick={() => setChoice({ report, decision })}
                    >
                      {DECISIONS[decision].action}
                    </Button>
                  ))}
              </div>
            ) : (
              <p className="mt-2 text-sm text-muted">
                {titleCase(report.status)} by @{report.resolvedBy}
                {report.resolvedAt && ` on ${fullDate(report.resolvedAt)}`}
              </p>
            )}
          </article>
        )}
      />
      {choice && (
        <NoteDialog
          title={`${DECISIONS[choice.decision].action}?`}
          explain={DECISIONS[choice.decision].explain}
          action={DECISIONS[choice.decision].action}
          run={(note) => admin.resolve(choice.report.id, choice.decision, note)}
          onClose={() => setChoice(null)}
        />
      )}
    </>
  );
}

function Users() {
  const [text, setText] = useState('');
  const [status, setStatus] = useState('');
  const [target, setTarget] = useState<AdminUser | null>(null);
  const term = useDeferredValue(text);
  const query = useInfiniteQuery({
    queryKey: ['admin', 'users', term, status],
    queryFn: ({ pageParam }) => admin.users(term, status, pageParam),
    initialPageParam: null as string | null,
    getNextPageParam: (last) => last.nextCursor,
  });
  const suspended = target?.status === 'SUSPENDED';
  return (
    <>
      <div className="flex gap-2 border-b px-4 py-3 sm:px-5">
        <input
          type="search"
          aria-label="Find a user"
          placeholder="Name, username or e-mail"
          value={text}
          onChange={(event) => setText(event.target.value)}
          className="h-10 min-w-0 flex-1 rounded-md border bg-surface px-3 placeholder:text-muted"
        />
        <select
          aria-label="Account status"
          className={SELECT}
          value={status}
          onChange={(event) => setStatus(event.target.value)}
        >
          <option value="">All</option>
          <option value="ACTIVE">Active</option>
          <option value="SUSPENDED">Suspended</option>
          <option value="DEACTIVATED">Deactivated</option>
        </select>
      </div>
      <InfiniteList
        query={query}
        empty={<EmptyState title="No matching users" />}
        render={(user) => (
          <div key={user.id} className="flex items-center gap-4 border-b px-4 py-3 sm:px-5">
            <div className="min-w-0 flex-1">
              <Link to={`/u/${user.username}`} className="font-semibold hover:underline">
                {user.displayName}
              </Link>
              <p className="truncate text-sm text-muted">
                @{user.username}, {user.email}
              </p>
              <p className="text-sm text-muted">
                {user.origin === 'SEEDED' ? 'Demo account' : 'Registered'}
                {user.admin && ', administrator'}
                {user.status !== 'ACTIVE' && (
                  <span className="font-semibold text-danger">, {user.status.toLowerCase()}</span>
                )}
              </p>
            </div>
            {!user.admin && user.status !== 'DEACTIVATED' && (
              <Button
                variant={user.status === 'SUSPENDED' ? 'outline' : 'danger'}
                aria-label={`${user.status === 'SUSPENDED' ? 'Reinstate' : 'Suspend'} @${user.username}`}
                onClick={() => setTarget(user)}
              >
                {user.status === 'SUSPENDED' ? 'Reinstate' : 'Suspend'}
              </Button>
            )}
          </div>
        )}
      />
      {target && (
        <NoteDialog
          title={`${suspended ? 'Reinstate' : 'Suspend'} @${target.username}?`}
          explain={
            suspended
              ? 'The profile and posts become visible again and the person can log in.'
              : DECISIONS.SUSPEND_USER.explain
          }
          action={suspended ? 'Reinstate account' : 'Suspend account'}
          run={(note) => (suspended ? admin.reinstate : admin.suspend)(target.id, note)}
          onClose={() => setTarget(null)}
        />
      )}
    </>
  );
}

const ACTIONS: Record<AuditEntry['action'], string> = {
  REMOVE_POST: 'removed a post by',
  SUSPEND_USER: 'suspended',
  REINSTATE_USER: 'reinstated',
  DISMISS_REPORT: 'dismissed a report about',
};

function History() {
  const query = useInfiniteQuery({
    queryKey: ['admin', 'audit'],
    queryFn: ({ pageParam }) => admin.audit(pageParam),
    initialPageParam: null as string | null,
    getNextPageParam: (last) => last.nextCursor,
  });
  return (
    <InfiniteList
      query={query}
      empty={
        <EmptyState title="No decisions yet">
          Every moderation decision is recorded here and cannot be changed.
        </EmptyState>
      }
      render={(entry) => (
        <div key={entry.id} className="border-b px-4 py-3.5 sm:px-5">
          <p>
            <strong className="font-semibold">@{entry.moderator}</strong> {ACTIONS[entry.action]}{' '}
            <strong className="font-semibold">@{entry.targetUser}</strong>
          </p>
          {entry.note && <p className="mt-0.5">{entry.note}</p>}
          <time dateTime={entry.createdAt} className="text-sm text-muted">
            {fullDate(entry.createdAt)}
          </time>
        </div>
      )}
    />
  );
}

function Statistics() {
  const { data, error, refetch } = useQuery({
    queryKey: ['admin', 'stats'],
    queryFn: admin.stats,
  });
  if (error) return <ErrorState error={error} onRetry={() => void refetch()} />;
  if (!data) return <Skeleton />;
  const rows: [string, number][] = [
    ['Registered accounts', data.registeredUsers],
    ['Demo accounts (synthetic)', data.seededUsers],
    ['Suspended accounts', data.suspendedUsers],
    ['Posts', data.posts],
    ['Replies', data.replies],
    ['Likes', data.likes],
    ['Reposts', data.reposts],
    ['Follows', data.follows],
    ['Open reports', data.openReports],
    ['People connected right now', data.connectedClients],
  ];
  const highest = Math.max(1, ...data.postsPerDay.map((day) => day.posts));
  return (
    <div className="px-4 py-5 sm:px-5">
      <h2 className="text-lg">Posts and replies per day</h2>
      <p className="text-sm text-muted">Last 14 days, highest day {formatCount(highest)}</p>
      <ol className="mt-4 flex h-40 items-end gap-1.5">
        {data.postsPerDay.map(({ day, posts }) => (
          <li
            key={day}
            title={`${day}: ${posts}`}
            className="flex h-full flex-1 flex-col justify-end gap-1 text-center text-xs text-muted"
          >
            <span className="sr-only">{`${day}: ${posts} posts`}</span>
            <span
              aria-hidden
              style={{ height: `${(posts / highest) * 100}%` }}
              className="min-h-px rounded-t-[3px] bg-accent"
            />
            <span aria-hidden>{Number(day.slice(8))}</span>
          </li>
        ))}
      </ol>
      <dl className="mt-6">
        {rows.map(([label, value]) => (
          <div key={label} className={cx('flex justify-between border-t py-2.5')}>
            <dt>{label}</dt>
            <dd className="font-semibold tabular-nums">{value.toLocaleString('en')}</dd>
          </div>
        ))}
      </dl>
    </div>
  );
}

const titleCase = (value: string) => value.charAt(0) + value.slice(1).toLowerCase();
