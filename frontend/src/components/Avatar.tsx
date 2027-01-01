import type { Author } from '../api/types';
import { cx } from './ui';

const SIZES = { sm: 'size-8 text-xs', md: 'size-11 text-base', xl: 'size-24 text-3xl sm:size-28' };
const TONES = [
  '#1f3a5f',
  '#2f5d50',
  '#7a2e3a',
  '#3b3f8f',
  '#8a4424',
  '#4b6b3c',
  '#20494d',
  '#5a4a78',
];

function initials(name: string): string {
  const words = name.trim().split(/\s+/);
  return (
    (words[0]?.[0] ?? '') + (words.length > 1 ? (words.at(-1)?.[0] ?? '') : '')
  ).toUpperCase();
}

/** Decorative: the name always stands next to it. */
export function Avatar({
  user,
  size = 'md',
  className,
}: {
  user: Pick<Author, 'username' | 'displayName' | 'avatarUrl'>;
  size?: keyof typeof SIZES;
  className?: string;
}) {
  const shape = cx('shrink-0 rounded-[22%] object-cover', SIZES[size], className);
  if (user.avatarUrl) {
    return <img src={user.avatarUrl} alt="" loading="lazy" className={cx(shape, 'bg-line')} />;
  }
  const hash = [...user.username].reduce((sum, char) => sum + char.charCodeAt(0), 0);
  return (
    <span
      aria-hidden
      style={{ background: TONES[hash % TONES.length] }}
      className={cx(shape, 'grid place-items-center font-display font-semibold text-white')}
    >
      {initials(user.displayName)}
    </span>
  );
}
