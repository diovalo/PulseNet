import { describe, expect, it } from 'vitest';
import { parseRichText } from './richText';

const kinds = (text: string) =>
  parseRichText(text)
    .filter((s) => s.kind !== 'text')
    .map((s) => `${s.kind}:${s.value}`);

describe('parseRichText', () => {
  it('splits text, tags, mentions and links without losing characters', () => {
    const text = 'Hi @Lena_B, see https://example.org/a#b. #Java #größe!';
    const segments = parseRichText(text);
    expect(segments.map((s) => s.value).join('')).toBe(text);
    expect(kinds(text)).toEqual([
      'mention:@Lena_B',
      'link:https://example.org/a#b',
      'hashtag:#Java',
      'hashtag:#größe',
    ]);
  });

  it('normalises link targets to lower case', () => {
    expect(parseRichText('#JAVA')[0]).toMatchObject({ tag: 'java' });
    expect(parseRichText('@Lena')[0]).toMatchObject({ username: 'lena' });
  });

  // The same cases as PostTextTest.java: both sides must agree on what a tag is.
  it.each(['#1', '#2026', 'a#b', '##double', '# space', 'me@example.org', '@ab', '@@double'])(
    'leaves %s alone',
    (text) => expect(kinds(text)).toEqual([]),
  );

  it('never produces a link with another scheme', () => {
    expect(kinds('javascript:alert(1) data:text/html,x')).toEqual([]);
  });
});
