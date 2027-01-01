import { Flag, Link2, Pencil, Trash2 } from 'lucide-react';
import { useState } from 'react';
import type { Post } from '../../api/types';
import { useAuth } from '../../auth/AuthProvider';
import { Menu, type MenuItem } from '../../components/Menu';
import { ConfirmDialog } from '../../components/ui';
import { showToast } from '../../lib/toast';
import { ReportDialog } from '../moderation/ReportDialog';
import { useCompose } from './ComposeProvider';
import { usePostActions } from './usePostActions';

export function PostMenu({ post }: { post: Post }) {
  const { user } = useAuth();
  const { openEdit } = useCompose();
  const { remove } = usePostActions(post);
  const [dialog, setDialog] = useState<'delete' | 'report' | null>(null);
  const own = user?.id === post.author?.id;

  const items: MenuItem[] = [
    {
      label: 'Copy link',
      icon: Link2,
      onSelect: () => {
        navigator.clipboard.writeText(`${location.origin}/post/${post.id}`).then(
          () => showToast('Link copied'),
          () => showToast('The browser did not allow copying', { tone: 'error' }),
        );
      },
    },
  ];
  if (user && own) {
    items.push(
      { label: 'Edit post', icon: Pencil, onSelect: () => openEdit(post) },
      { label: 'Delete post', icon: Trash2, danger: true, onSelect: () => setDialog('delete') },
    );
  } else if (user) {
    items.push({ label: 'Report post', icon: Flag, onSelect: () => setDialog('report') });
  }

  return (
    <>
      <Menu label={`More options for the post by ${post.author?.displayName}`} items={items} />
      {dialog === 'delete' && (
        <ConfirmDialog
          title="Delete this post?"
          text="It disappears from all feeds, profiles and bookmarks. This cannot be undone."
          action="Delete post"
          busy={remove.isPending}
          onClose={() => setDialog(null)}
          onConfirm={() => remove.mutate(undefined, { onSettled: () => setDialog(null) })}
        />
      )}
      {dialog === 'report' && (
        <ReportDialog target={{ kind: 'post', id: post.id }} onClose={() => setDialog(null)} />
      )}
    </>
  );
}
