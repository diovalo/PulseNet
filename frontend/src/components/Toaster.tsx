import { X } from 'lucide-react';
import { Link } from 'react-router';
import { dismissToast, useToasts } from '../lib/toast';
import { cx } from './ui';

export function Toaster() {
  const toasts = useToasts();
  return (
    <div
      aria-live="polite"
      className="fixed inset-x-3 bottom-20 z-50 flex flex-col items-center gap-2 sm:bottom-6 md:right-auto md:left-6 md:items-start"
    >
      {toasts.map((toast) => (
        <div
          key={toast.id}
          className={cx(
            'flex w-full max-w-sm items-center gap-2 rounded-lg py-1.5 pr-1.5 pl-4 text-[0.95rem] shadow-lg',
            toast.tone === 'error' ? 'bg-danger-soft text-danger' : 'bg-ink text-surface',
          )}
        >
          <p className="flex-1 py-1.5">{toast.text}</p>
          {toast.href && (
            <Link
              to={toast.href}
              onClick={() => dismissToast(toast.id)}
              className="rounded px-2 py-1.5 font-semibold underline underline-offset-4"
            >
              View
            </Link>
          )}
          <button
            type="button"
            aria-label="Dismiss"
            onClick={() => dismissToast(toast.id)}
            className="grid size-9 place-items-center rounded"
          >
            <X aria-hidden className="size-4" />
          </button>
        </div>
      ))}
    </div>
  );
}
