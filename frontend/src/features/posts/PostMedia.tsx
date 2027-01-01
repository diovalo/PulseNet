import type { PostMedia as Media } from '../../api/types';
import { cx } from '../../components/ui';

export function PostMedia({ media, className }: { media: Media[]; className?: string }) {
  if (media.length === 0) return null;
  const single = media.length === 1;
  return (
    <div
      className={cx('grid gap-1 overflow-hidden rounded-lg', !single && 'grid-cols-2', className)}
    >
      {media.map((item, i) => (
        <a
          key={item.url}
          href={item.url}
          target="_blank"
          rel="noreferrer"
          className={cx(media.length === 3 && i === 0 && 'col-span-2')}
        >
          <img
            src={item.url}
            alt={item.altText || 'Image without a description'}
            width={item.width}
            height={item.height}
            loading="lazy"
            className={cx(
              'w-full bg-line object-cover',
              single ? 'max-h-[30rem]' : 'aspect-[4/3] h-full',
            )}
          />
        </a>
      ))}
    </div>
  );
}
