import { createContext, useContext, useMemo, useState, type ReactNode } from 'react';
import type { Post } from '../../api/types';
import { Dialog } from '../../components/ui';
import { Composer } from './Composer';
import { QuotedPost } from './PostItem';

type Open = { kind: 'post' } | { kind: 'quote' | 'edit'; post: Post } | null;

interface Compose {
  openPost: () => void;
  openQuote: (post: Post) => void;
  openEdit: (post: Post) => void;
}

const ComposeContext = createContext<Compose | null>(null);
const TITLES = { post: 'Create post', quote: 'Quote post', edit: 'Edit post' };

export function ComposeProvider({ children }: { children: ReactNode }) {
  const [open, setOpen] = useState<Open>(null);
  const close = () => setOpen(null);
  const value = useMemo<Compose>(
    () => ({
      openPost: () => setOpen({ kind: 'post' }),
      openQuote: (post) => setOpen({ kind: 'quote', post }),
      openEdit: (post) => setOpen({ kind: 'edit', post }),
    }),
    [],
  );
  return (
    <ComposeContext value={value}>
      {children}
      {open && (
        <Dialog title={TITLES[open.kind]} onClose={close}>
          <Composer mode={open} autoFocus onDone={close} />
          {open.kind === 'quote' && (
            <QuotedPost
              quote={{
                id: open.post.id,
                available: true,
                author: open.post.author,
                content: open.post.content,
                media: open.post.media,
                createdAt: open.post.createdAt,
              }}
            />
          )}
        </Dialog>
      )}
    </ComposeContext>
  );
}

export function useCompose(): Compose {
  const compose = useContext(ComposeContext);
  if (!compose) throw new Error('useCompose needs a ComposeProvider');
  return compose;
}
