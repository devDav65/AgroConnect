import { describe, expect, it } from 'vitest';
import { formatTgPhone, isValidTgPhone, normalizeTgPhone, tgPhoneSchema } from './phone';

describe('normalizeTgPhone', () => {
  it.each([
    ['90123456', '+22890123456'],
    ['90 12 34 56', '+22890123456'],
    ['+228 90-12-34-56', '+22890123456'],
    ['0022890123456', '+22890123456'],
    ['22890123456', '+22890123456'],
    ['(+228) 90.12.34.56', '+22890123456'],
  ])('normalizes %s', (input, expected) => {
    expect(normalizeTgPhone(input)).toBe(expected);
  });

  it.each(['', '9012345', '901234567', '+22990123456', '+228 9012 345a', '+33612345678'])(
    'rejects %s',
    (input) => {
      expect(normalizeTgPhone(input)).toBeNull();
    },
  );
});

describe('isValidTgPhone', () => {
  it('accepts only strict E.164', () => {
    expect(isValidTgPhone('+22890123456')).toBe(true);
    expect(isValidTgPhone('90123456')).toBe(false);
    expect(isValidTgPhone('+228 90123456')).toBe(false);
  });
});

describe('formatTgPhone', () => {
  it('groups digits by pairs', () => {
    expect(formatTgPhone('+22890123456')).toBe('+228 90 12 34 56');
  });

  it('returns invalid input unchanged', () => {
    expect(formatTgPhone('abc')).toBe('abc');
  });
});

describe('tgPhoneSchema', () => {
  it('parses and normalizes', () => {
    expect(tgPhoneSchema.parse(' 90 12 34 56 ')).toBe('+22890123456');
  });

  it('reports an i18n key on failure', () => {
    const result = tgPhoneSchema.safeParse('123');
    expect(result.success).toBe(false);
    expect(result.error?.issues[0]?.message).toBe('phone.invalid');
  });
});
