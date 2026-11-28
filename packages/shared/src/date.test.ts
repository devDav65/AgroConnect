import { describe, expect, it } from 'vitest';
import { formatDateLome, formatDateTimeLome, LOME_TIME_ZONE } from './date';

describe('dates in Africa/Lome', () => {
  it('uses the Lomé time zone (UTC+0)', () => {
    expect(LOME_TIME_ZONE).toBe('Africa/Lome');
    // 23:30 UTC reste le même jour à Lomé (UTC+0), contrairement à Paris (UTC+1).
    expect(formatDateLome('2026-11-27T23:30:00Z')).toBe('27 novembre 2026');
  });

  it('formats date and time', () => {
    expect(formatDateTimeLome(new Date('2026-11-27T14:05:00Z'))).toBe('27/11/2026 14:05');
  });

  it('rejects invalid dates', () => {
    expect(() => formatDateLome('not a date')).toThrow(RangeError);
  });
});
