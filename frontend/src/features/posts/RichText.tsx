import { Link } from 'react-router';
import { parseRichText } from '../../lib/richText';

const LINK = 'link';

export function RichText({ content, className }: { content: string; className?: string }) {
  return (
    <p className={className} style={{ whiteSpace: 'pre-line' }}>
      {parseRichText(content).map((segment, i) => {
        switch (segment.kind) {
          case 'hashtag':
            return (
              <Link key={i} to={`/tag/${encodeURIComponent(segment.tag)}`} className={LINK}>
                {segment.value}
              </Link>
            );
          case 'mention':
            return (
              <Link key={i} to={`/u/${segment.username}`} className={LINK}>
                {segment.value}
              </Link>
            );
          case 'link':
            return (
              <a
                key={i}
                href={segment.href}
                target="_blank"
                rel="noopener noreferrer nofollow"
                className={LINK}
              >
                {segment.value.replace(/^https?:\/\//, '')}
              </a>
            );
          default:
            return segment.value;
        }
      })}
    </p>
  );
}
