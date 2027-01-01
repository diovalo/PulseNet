import { describe, expect, it } from 'vitest';
import { describeDevice, formatCount, plural, timeAgo } from './format';

describe('timeAgo', () => {
  const now = new Date('2026-06-15T12:00:00Z').getTime();
  it.each([
    ['2026-06-15T11:59:40Z', 'now'],
    ['2026-06-15T12:00:30Z', 'now'], // clock of the server slightly ahead
    ['2026-06-15T11:55:00Z', '5m'],
    ['2026-06-15T09:00:00Z', '3h'],
    ['2026-06-12T12:00:00Z', '3d'],
    ['2026-03-02T12:00:00Z', 'Mar 2'],
    ['2024-03-02T12:00:00Z', 'Mar 2, 2024'],
  ])('%s is shown as %s', (iso, expected) => expect(timeAgo(iso, now)).toBe(expected));
});

describe('numbers', () => {
  it('shortens large counts', () => expect(formatCount(12_345)).toBe('12.3K'));
  it('chooses the right noun', () => {
    expect(plural(1, 'post')).toBe('1 post');
    expect(plural(2, 'person', 'people')).toBe('2 people');
  });
});

describe('describeDevice', () => {
  it.each([
    [null, 'Unknown device'],
    ['Mozilla/5.0 (Windows NT 10.0) Chrome/140.0 Safari/537.36 Edg/140.0', 'Edge on Windows'],
    ['Mozilla/5.0 (X11; Linux x86_64) Firefox/140.0', 'Firefox on Linux'],
    ['Mozilla/5.0 (iPhone; CPU iPhone OS 19) Version/19.0 Safari/604.1', 'Safari on iOS'],
    ['curl/8', 'Unknown browser on an unknown system'],
  ])('%s', (agent, expected) => expect(describeDevice(agent)).toBe(expected));
});
