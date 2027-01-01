import { useSyncExternalStore } from 'react';

export interface Toast {
  id: number;
  text: string;
  tone: 'info' | 'error';
  href?: string;
}

const LIFETIME_MS = 5_000;
let toasts: Toast[] = [];
let nextId = 1;
const listeners = new Set<() => void>();

function publish(next: Toast[]) {
  toasts = next;
  listeners.forEach((listener) => listener());
}

export function dismissToast(id: number) {
  publish(toasts.filter((toast) => toast.id !== id));
}

export function showToast(text: string, options: { tone?: Toast['tone']; href?: string } = {}) {
  const id = nextId++;
  publish([...toasts.slice(-2), { id, text, tone: options.tone ?? 'info', href: options.href }]);
  setTimeout(() => dismissToast(id), LIFETIME_MS);
}

export function useToasts(): Toast[] {
  return useSyncExternalStore(
    (listener) => {
      listeners.add(listener);
      return () => listeners.delete(listener);
    },
    () => toasts,
  );
}
