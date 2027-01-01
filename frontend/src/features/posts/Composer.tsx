import { useMutation, useQueryClient } from '@tanstack/react-query';
import { ImagePlus, X } from 'lucide-react';
import { useEffect, useId, useLayoutEffect, useRef, useState } from 'react';

import { posts } from '../../api/endpoints';
import type { Post, UploadedMedia } from '../../api/types';
import { useAuth } from '../../auth/AuthProvider';
import { Avatar } from '../../components/Avatar';
import { Button, cx, FormError } from '../../components/ui';
import { patchPost, POSTS } from '../../lib/postCache';
import { showToast } from '../../lib/toast';

export const MAX_LENGTH = 500;
const MAX_IMAGES = 4;
const MAX_BYTES = 5 * 1024 * 1024;

type Mode =
  | { kind: 'post' }
  | { kind: 'reply'; parentId: number }
  | { kind: 'quote'; post: Post }
  | { kind: 'edit'; post: Post };

const LABELS = {
  post: { prompt: 'What is happening?', action: 'Post', done: 'Posted' },
  reply: { prompt: 'Write your reply', action: 'Reply', done: 'Reply sent' },
  quote: { prompt: 'Add your comment', action: 'Quote', done: 'Posted' },
  edit: { prompt: 'Edit your post', action: 'Save changes', done: 'Changes saved' },
};

interface Image extends UploadedMedia {
  altText: string;
}

export function Composer({
  mode,
  autoFocus,
  onDone,
}: {
  mode: Mode;
  autoFocus?: boolean;
  onDone?: () => void;
}) {
  const { user } = useAuth();
  const client = useQueryClient();
  const labels = LABELS[mode.kind];
  const inputId = useId();
  const textarea = useRef<HTMLTextAreaElement>(null);
  const fileInput = useRef<HTMLInputElement>(null);
  const [text, setText] = useState(mode.kind === 'edit' ? mode.post.content : '');
  const [images, setImages] = useState<Image[]>([]);

  useLayoutEffect(() => {
    const element = textarea.current;
    if (!element) return;
    element.style.height = 'auto';
    element.style.height = `${element.scrollHeight}px`;
  }, [text]);

  useEffect(() => {
    if (!autoFocus) return;
    const element = textarea.current;
    element?.focus();
    element?.setSelectionRange(element.value.length, element.value.length);
  }, [autoFocus]);

  const upload = useMutation({
    mutationFn: async (files: File[]) => {
      for (const file of files) {
        if (!['image/jpeg', 'image/png'].includes(file.type)) {
          throw new Error(`${file.name} is not a JPEG or PNG image.`);
        }
        if (file.size > MAX_BYTES) throw new Error(`${file.name} is larger than 5 MB.`);
        const stored = await posts.upload(file);
        setImages((current) => [...current, { ...stored, altText: '' }]);
      }
    },
  });

  const submit = useMutation({
    mutationFn: () => {
      const content = text.trim();
      const media = images.map(({ id, altText }) => ({ mediaId: id, altText }));
      switch (mode.kind) {
        case 'reply':
          return posts.reply(mode.parentId, { content, media });
        case 'edit':
          return posts.edit(mode.post.id, content);
        case 'quote':
          return posts.create({ content, media, quoteOfId: mode.post.id });
        default:
          return posts.create({ content, media });
      }
    },
    onSuccess: (post) => {
      if (mode.kind === 'edit') {
        patchPost(client, post.id, () => ({ content: post.content, editedAt: post.editedAt }));
      } else {
        if (mode.kind === 'reply') {
          patchPost(client, mode.parentId, (p) => ({ replyCount: p.replyCount + 1 }));
        }
        void client.invalidateQueries({ queryKey: [POSTS] });
        void client.invalidateQueries({ queryKey: ['profile', user?.username] });
      }
      setText('');
      setImages([]);
      showToast(
        labels.done,
        mode.kind === 'edit' || mode.kind === 'reply' ? {} : { href: `/post/${post.id}` },
      );
      onDone?.();
    },
  });

  if (!user) return null;
  const remaining = MAX_LENGTH - text.length;
  const empty = text.trim() === '' && images.length === 0;
  const canSubmit = !empty && remaining >= 0 && !upload.isPending;

  return (
    <form
      onSubmit={(event) => {
        event.preventDefault();
        if (canSubmit && !submit.isPending) submit.mutate();
      }}
      className="flex gap-3"
    >
      <Avatar user={user} />
      <div className="min-w-0 flex-1">
        <label htmlFor={inputId} className="sr-only">
          {labels.prompt}
        </label>
        <textarea
          ref={textarea}
          id={inputId}
          rows={mode.kind === 'post' ? 2 : 3}
          value={text}
          placeholder={labels.prompt}
          aria-describedby={`${inputId}-count`}
          onChange={(event) => setText(event.target.value)}
          onKeyDown={(event) => {
            if (event.key === 'Enter' && (event.ctrlKey || event.metaKey)) {
              event.currentTarget.form?.requestSubmit();
            }
          }}
          className="block w-full resize-none overflow-hidden bg-transparent pt-2 text-lg outline-none placeholder:text-muted"
        />
        {images.length > 0 && (
          <ul className="mt-2 space-y-2">
            {images.map((image) => (
              <li key={image.id} className="flex items-center gap-3">
                <img src={image.url} alt="" className="size-16 rounded-md object-cover" />
                <input
                  aria-label="Image description"
                  placeholder="Describe this image for people who cannot see it"
                  maxLength={300}
                  value={image.altText}
                  onChange={(event) =>
                    setImages((all) =>
                      all.map((i) =>
                        i.id === image.id ? { ...i, altText: event.target.value } : i,
                      ),
                    )
                  }
                  className="min-w-0 flex-1 rounded-md border bg-surface px-3 py-2 text-sm"
                />
                <button
                  type="button"
                  aria-label="Remove image"
                  onClick={() => setImages((all) => all.filter((i) => i.id !== image.id))}
                  className="grid size-10 place-items-center rounded-md hover:bg-hover"
                >
                  <X aria-hidden className="size-4" />
                </button>
              </li>
            ))}
          </ul>
        )}
        {(submit.error || upload.error) && (
          <div className="mt-2">
            <FormError error={submit.error ?? upload.error} />
          </div>
        )}
        <div className="mt-2 flex items-center gap-2">
          {mode.kind !== 'edit' && (
            <>
              <input
                ref={fileInput}
                type="file"
                accept="image/jpeg,image/png"
                multiple
                hidden
                data-testid="image-input"
                onChange={(event) => {
                  const files = [...(event.target.files ?? [])].slice(
                    0,
                    MAX_IMAGES - images.length,
                  );
                  if (files.length) upload.mutate(files);
                  event.target.value = '';
                }}
              />
              <button
                type="button"
                aria-label="Add images"
                disabled={images.length >= MAX_IMAGES || upload.isPending}
                onClick={() => fileInput.current?.click()}
                className="-ml-2 grid size-10 place-items-center rounded-md text-accent-text hover:bg-hover disabled:opacity-40"
              >
                <ImagePlus aria-hidden className="size-5" />
              </button>
            </>
          )}
          {upload.isPending && <span className="text-sm text-muted">Uploading</span>}
          <span className="flex-1" />
          <span
            id={`${inputId}-count`}
            className={cx(
              'text-sm tabular-nums',
              remaining < 0 ? 'font-semibold text-danger' : 'text-muted',
              remaining > 100 && 'sr-only',
            )}
          >
            {remaining} characters left
          </span>
          <Button type="submit" busy={submit.isPending} disabled={!canSubmit}>
            {labels.action}
          </Button>
        </div>
      </div>
    </form>
  );
}
