export type Segment =
  | { kind: 'text'; value: string }
  | { kind: 'hashtag'; value: string; tag: string }
  | { kind: 'mention'; value: string; username: string }
  | { kind: 'link'; value: string; href: string };

/** Mirrors PostText.java, so exactly those tags and mentions become links that the server indexes. */
const TOKEN = new RegExp(
  [
    '(?<link>https?://[^\\s<>"]+[^\\s<>".,;:!?)\\]])',
    '(?<![\\p{L}\\p{N}_#&/])#(?<tag>(?=[\\p{N}_]*\\p{L})[\\p{L}\\p{N}_]{1,50})(?![\\p{L}\\p{N}_])',
    '(?<![A-Za-z0-9_@.])@(?<mention>[A-Za-z0-9_]{3,30})(?![A-Za-z0-9_])',
  ].join('|'),
  'gu',
);

export function parseRichText(content: string): Segment[] {
  const segments: Segment[] = [];
  let end = 0;
  for (const match of content.matchAll(TOKEN)) {
    if (match.index > end) segments.push({ kind: 'text', value: content.slice(end, match.index) });
    const value = match[0];
    const { link, tag, mention } = match.groups ?? {};
    if (link) segments.push({ kind: 'link', value, href: link });
    else if (tag) segments.push({ kind: 'hashtag', value, tag: tag.toLowerCase() });
    else if (mention) segments.push({ kind: 'mention', value, username: mention.toLowerCase() });
    end = match.index + value.length;
  }
  if (end < content.length) segments.push({ kind: 'text', value: content.slice(end) });
  return segments;
}
