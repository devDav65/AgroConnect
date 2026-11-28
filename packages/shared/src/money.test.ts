import { describe, expect, it } from 'vitest';
import { formatXof } from './money';

const normalizeSpaces = (s: string) => s.replace(/[\u00a0\u202f]/g, ' ');

describe('formatXof', () => {
  it('formats with thousands separators and FCFA unit', () => {
    expect(normalizeSpaces(formatXof(150000))).toBe('150 000 FCFA');
    expect(normalizeSpaces(formatXof(0))).toBe('0 FCFA');
    expect(normalizeSpaces(formatXof(1234567890))).toBe('1 234 567 890 FCFA');
  });

  it('keeps the unit on the same line (non-breaking space)', () => {
    expect(formatXof(500)).toContain(`${String.fromCharCode(0xa0)}FCFA`);
  });

  it('rejects non-integer amounts', () => {
    expect(() => formatXof(10.5)).toThrow(RangeError);
    expect(() => formatXof(Number.NaN)).toThrow(RangeError);
  });
});
