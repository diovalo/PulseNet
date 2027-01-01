import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Clock, Search, X } from 'lucide-react';
import { useDeferredValue, useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router';
import { search } from '../../api/endpoints';
import { useAuth } from '../../auth/AuthProvider';
import { Avatar } from '../../components/Avatar';

const MAX_QUERY = 80;

/** Search field with people suggestions while typing and recent searches while empty. */
export function SearchBox({ initial = '' }: { initial?: string }) {
  const { user } = useAuth();
  const navigate = useNavigate();
  const client = useQueryClient();
  const root = useRef<HTMLFormElement>(null);
  const [text, setText] = useState(initial);
  const [open, setOpen] = useState(false);
  const term = useDeferredValue(text.trim());

  const recent = useQuery({
    queryKey: ['recent-searches'],
    queryFn: search.recent,
    enabled: !!user && open,
  });
  const people = useQuery({
    queryKey: ['search-suggestions', term],
    queryFn: () => search.users(term, null, 5),
    enabled: open && term.length >= 2,
  });
  const remember = useMutation({
    mutationFn: search.remember,
    onSuccess: (list) => client.setQueryData(['recent-searches'], list),
  });
  const forget = useMutation({
    mutationFn: search.forget,
    onSuccess: () => client.invalidateQueries({ queryKey: ['recent-searches'] }),
  });

  const submit = (query: string) => {
    const value = query.trim();
    if (!value) return;
    if (user) remember.mutate(value);
    setText(value);
    setOpen(false);
    (document.activeElement as HTMLElement | null)?.blur();
    void navigate(`/search?q=${encodeURIComponent(value)}`);
  };

  const showRecent = open && term === '' && !!recent.data?.length;
  const showPeople = open && term.length >= 2 && !!people.data?.items.length;

  return (
    <form
      ref={root}
      role="search"
      className="relative"
      onSubmit={(event) => {
        event.preventDefault();
        submit(text);
      }}
      onFocus={() => setOpen(true)}
      onBlur={(event) => !root.current?.contains(event.relatedTarget) && setOpen(false)}
      onKeyDown={(event) => event.key === 'Escape' && setOpen(false)}
    >
      <Search aria-hidden className="pointer-events-none absolute top-3 left-3 size-5 text-muted" />
      <input
        type="search"
        aria-label="Search PulseNet"
        placeholder="Search PulseNet"
        autoComplete="off"
        maxLength={MAX_QUERY}
        value={text}
        onChange={(event) => setText(event.target.value)}
        className="h-11 w-full rounded-md border bg-surface pr-3 pl-10 placeholder:text-muted"
      />
      {(showRecent || showPeople) && (
        <div className="absolute inset-x-0 top-12 z-30 rounded-lg border bg-surface py-1.5 shadow-lg">
          {showRecent && (
            <>
              <div className="flex items-center justify-between px-3.5 py-1">
                <h3 className="text-base">Recent searches</h3>
                <button
                  type="button"
                  onClick={() => forget.mutate(undefined)}
                  className="rounded px-1 text-sm link"
                >
                  Clear all
                </button>
              </div>
              <ul>
                {recent.data?.map((query) => (
                  <li key={query} className="flex items-center hover:bg-hover">
                    <button
                      type="button"
                      onClick={() => submit(query)}
                      className="flex min-h-10 min-w-0 flex-1 items-center gap-3 px-3.5 text-left"
                    >
                      <Clock aria-hidden className="size-4 shrink-0 text-muted" />
                      <span className="truncate">{query}</span>
                    </button>
                    <button
                      type="button"
                      aria-label={`Forget "${query}"`}
                      onClick={() => forget.mutate(query)}
                      className="grid size-10 place-items-center text-muted hover:text-ink"
                    >
                      <X aria-hidden className="size-4" />
                    </button>
                  </li>
                ))}
              </ul>
            </>
          )}
          {showPeople && (
            <ul>
              {people.data?.items.map((person) => (
                <li key={person.id}>
                  <Link
                    to={`/u/${person.username}`}
                    onClick={() => setOpen(false)}
                    className="flex items-center gap-3 px-3.5 py-2 hover:bg-hover"
                  >
                    <Avatar user={person} size="sm" />
                    <span className="min-w-0 leading-tight">
                      <span className="block truncate font-semibold">{person.displayName}</span>
                      <span className="block truncate text-sm text-muted">@{person.username}</span>
                    </span>
                  </Link>
                </li>
              ))}
            </ul>
          )}
        </div>
      )}
    </form>
  );
}
