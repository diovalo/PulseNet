import { ChevronLeft, LoaderCircle } from 'lucide-react';
import {
  useId,
  useLayoutEffect,
  useRef,
  useState,
  type ButtonHTMLAttributes,
  type InputHTMLAttributes,
  type ReactNode,
  type TextareaHTMLAttributes,
} from 'react';
import { useNavigate } from 'react-router';
import { messageOf } from '../api/client';

export const cx = (...names: (string | false | null | undefined)[]) =>
  names.filter(Boolean).join(' ');

type Variant = 'primary' | 'soft' | 'outline' | 'quiet' | 'danger';

const VARIANTS: Record<Variant, string> = {
  primary: 'bg-accent text-white hover:brightness-110',
  soft: 'bg-accent-soft text-accent-text hover:brightness-97 dark:hover:brightness-110',
  outline: 'border bg-surface hover:bg-hover',
  quiet: 'hover:bg-hover',
  danger: 'border text-danger hover:bg-danger-soft',
};

interface ButtonProps extends ButtonHTMLAttributes<HTMLButtonElement> {
  variant?: Variant;
  busy?: boolean;
}

export function Button({
  variant = 'primary',
  busy,
  className,
  children,
  disabled,
  type = 'button',
  ...rest
}: ButtonProps) {
  return (
    <button
      type={type}
      disabled={disabled || busy}
      aria-busy={busy || undefined}
      className={cx(
        'inline-flex min-h-10 items-center justify-center gap-2 rounded-md px-4 text-[0.95rem] font-semibold transition-colors disabled:opacity-50',
        VARIANTS[variant],
        className,
      )}
      {...rest}
    >
      {busy && <LoaderCircle aria-hidden className="size-4 animate-spin" />}
      {children}
    </button>
  );
}

const CONTROL =
  'w-full rounded-md border bg-surface px-3 py-2.5 placeholder:text-muted aria-invalid:border-danger';

interface FieldProps {
  label: string;
  error?: string;
  hint?: string;
}

export function TextField({
  label,
  error,
  hint,
  className,
  ...rest
}: FieldProps & InputHTMLAttributes<HTMLInputElement>) {
  const id = useId();
  return (
    <div className={className}>
      <label htmlFor={id} className="mb-1 block text-sm font-semibold">
        {label}
      </label>
      <input
        id={id}
        className={CONTROL}
        aria-invalid={error ? true : undefined}
        aria-describedby={error || hint ? `${id}-note` : undefined}
        {...rest}
      />
      <FieldNote id={`${id}-note`} error={error} hint={hint} />
    </div>
  );
}

export function TextAreaField({
  label,
  error,
  hint,
  ...rest
}: FieldProps & TextareaHTMLAttributes<HTMLTextAreaElement>) {
  const id = useId();
  return (
    <div>
      <label htmlFor={id} className="mb-1 block text-sm font-semibold">
        {label}
      </label>
      <textarea
        id={id}
        className={CONTROL}
        aria-invalid={error ? true : undefined}
        aria-describedby={error || hint ? `${id}-note` : undefined}
        {...rest}
      />
      <FieldNote id={`${id}-note`} error={error} hint={hint} />
    </div>
  );
}

function FieldNote({ id, error, hint }: { id: string; error?: string; hint?: string }) {
  if (!error && !hint) return null;
  return (
    <p id={id} className={cx('mt-1 text-sm', error ? 'text-danger' : 'text-muted')}>
      {error ?? hint}
    </p>
  );
}

export function FormError({ error }: { error: unknown }) {
  return error ? (
    <p role="alert" className="rounded-md bg-danger-soft px-3 py-2.5 text-sm text-danger">
      {messageOf(error)}
    </p>
  ) : null;
}

/** Native dialog: focus trap, Escape and inert background come from the browser. */
export function Dialog({
  title,
  onClose,
  children,
}: {
  title: string;
  onClose: () => void;
  children: ReactNode;
}) {
  const ref = useRef<HTMLDialogElement>(null);
  const titleId = useId();
  const [shown, setShown] = useState(false);
  // The content mounts only once the dialog is visible. Before that it has no size and cannot take
  // the focus, so a text field that measures its own height would collapse.
  useLayoutEffect(() => {
    const dialog = ref.current;
    if (dialog && !dialog.open) dialog.showModal();
    setShown(true);
    return () => dialog?.close();
  }, []);
  return (
    <dialog
      ref={ref}
      aria-labelledby={titleId}
      onCancel={(event) => {
        event.preventDefault();
        onClose();
      }}
      onMouseDown={(event) => event.target === ref.current && onClose()}
      className="max-h-[90dvh] w-[min(36rem,calc(100vw-1.5rem))] overflow-y-auto rounded-xl border bg-surface p-0"
    >
      <div className="p-5">
        <div className="mb-4 flex items-center justify-between gap-4">
          <h2 id={titleId} className="text-xl">
            {title}
          </h2>
          <Button variant="quiet" className="-mr-2" onClick={onClose}>
            Close
          </Button>
        </div>
        {shown && children}
      </div>
    </dialog>
  );
}

export function ConfirmDialog({
  title,
  text,
  action,
  busy,
  onConfirm,
  onClose,
}: {
  title: string;
  text: string;
  action: string;
  busy?: boolean;
  onConfirm: () => void;
  onClose: () => void;
}) {
  return (
    <Dialog title={title} onClose={onClose}>
      <p className="text-muted">{text}</p>
      <div className="mt-5 flex justify-end gap-2">
        <Button variant="danger" busy={busy} onClick={onConfirm}>
          {action}
        </Button>
      </div>
    </Dialog>
  );
}

export function PageHeader({
  title,
  back,
  children,
}: {
  title: string;
  back?: boolean;
  children?: ReactNode;
}) {
  const navigate = useNavigate();
  return (
    <header className="sticky top-0 z-10 border-b bg-surface">
      <div className="flex min-h-14 items-center gap-2 px-4 sm:px-5">
        {back && (
          <button
            type="button"
            aria-label="Back"
            onClick={() => (window.history.length > 1 ? navigate(-1) : navigate('/'))}
            className="-ml-2 grid size-10 place-items-center rounded-md hover:bg-hover"
          >
            <ChevronLeft aria-hidden className="size-5" />
          </button>
        )}
        <h1 className="text-xl">{title}</h1>
      </div>
      {children}
    </header>
  );
}

export interface TabItem<T extends string> {
  value: T;
  label: string;
}

export function Tabs<T extends string>({
  label,
  items,
  value,
  onChange,
}: {
  label: string;
  items: TabItem<T>[];
  value: T;
  onChange: (value: T) => void;
}) {
  return (
    <div role="group" aria-label={label} className="flex overflow-x-auto px-2 sm:px-3">
      {items.map((item) => (
        <button
          key={item.value}
          type="button"
          aria-pressed={item.value === value}
          onClick={() => onChange(item.value)}
          className={cx(
            'min-h-11 border-b-[3px] px-2.5 sm:px-3 font-semibold whitespace-nowrap transition-colors',
            item.value === value
              ? 'border-accent-text text-ink'
              : 'border-transparent text-muted hover:text-ink',
          )}
        >
          {item.label}
        </button>
      ))}
    </div>
  );
}

export function Skeleton({ rows = 4 }: { rows?: number }) {
  return (
    <div role="status" aria-label="Loading">
      {Array.from({ length: rows }, (_, i) => (
        <div key={i} className="flex animate-pulse gap-3 border-b px-4 py-4 sm:px-5">
          <div className="size-11 shrink-0 rounded-[10px] bg-line" />
          <div className="flex-1 space-y-2.5 pt-1">
            <div className="h-3.5 w-2/5 rounded bg-line" />
            <div className="h-3.5 w-11/12 rounded bg-line" />
            <div className="h-3.5 w-3/5 rounded bg-line" />
          </div>
        </div>
      ))}
    </div>
  );
}

export function EmptyState({ title, children }: { title: string; children?: ReactNode }) {
  return (
    <div className="px-6 py-14 text-center">
      <h2 className="text-lg">{title}</h2>
      {children && <div className="mx-auto mt-1.5 max-w-sm text-muted">{children}</div>}
    </div>
  );
}

export function ErrorState({ error, onRetry }: { error: unknown; onRetry?: () => void }) {
  return (
    <div role="alert" className="px-6 py-14 text-center">
      <h2 className="text-lg">This could not be loaded</h2>
      <p className="mx-auto mt-1.5 max-w-sm text-muted">{messageOf(error)}</p>
      {onRetry && (
        <Button variant="outline" className="mt-4" onClick={onRetry}>
          Try again
        </Button>
      )}
    </div>
  );
}
