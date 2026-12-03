import { describe, expect, it } from 'vitest';
import { errorMessageKey, isProblem, KNOWN_ERROR_CODES, toProblem } from './errors';

describe('toProblem', () => {
  it('keeps the business code and its details', () => {
    expect(
      toProblem(400, { code: 'OTP_INVALID', detail: 'Code faux', remainingAttempts: 3 }),
    ).toEqual({ code: 'OTP_INVALID', status: 400, remainingAttempts: 3 });
    expect(toProblem(429, { code: 'OTP_RESEND_TOO_EARLY', retryAfterSeconds: 42 })).toEqual({
      code: 'OTP_RESEND_TOO_EARLY',
      status: 429,
      retryAfterSeconds: 42,
    });
    expect(toProblem(400, { code: 'PASSWORD_TOO_WEAK', reason: 'TOO_COMMON' }).reason).toBe(
      'TOO_COMMON',
    );
  });

  it('never exposes the raw server message', () => {
    const problem = toProblem(400, { code: 'OTP_EXPIRED', detail: 'stack trace…', title: 'x' });
    expect(Object.keys(problem).sort()).toEqual(['code', 'status']);
  });

  it.each([
    [500, null, 'INTERNAL_ERROR'],
    [503, '<html>', 'INTERNAL_ERROR'],
    [401, {}, 'UNAUTHENTICATED'],
    [429, undefined, 'TOO_MANY_REQUESTS'],
    [400, { code: 'not a code <script>' }, 'UNKNOWN'],
    [418, { code: 42 }, 'UNKNOWN'],
  ])('falls back on status %i', (status, body, code) => {
    expect(toProblem(status, body).code).toBe(code);
  });
});

describe('errorMessageKey', () => {
  it('maps known codes to themselves', () => {
    expect(errorMessageKey({ code: 'OTP_EXPIRED' })).toBe('OTP_EXPIRED');
    expect(errorMessageKey({ code: 'NETWORK' })).toBe('NETWORK');
  });

  it('details a refused password by reason', () => {
    expect(errorMessageKey({ code: 'PASSWORD_TOO_WEAK', reason: 'CONTAINS_PHONE_NUMBER' })).toBe(
      'PASSWORD_TOO_WEAK_CONTAINS_PHONE_NUMBER',
    );
    expect(errorMessageKey({ code: 'PASSWORD_TOO_WEAK', reason: 'WHATEVER' })).toBe(
      'PASSWORD_TOO_WEAK',
    );
  });

  it('uses the generic message for unknown codes', () => {
    expect(errorMessageKey({ code: 'SOMETHING_NEW' })).toBe('UNKNOWN');
  });

  it('every known code maps to a key that is itself known', () => {
    for (const code of KNOWN_ERROR_CODES) {
      expect(KNOWN_ERROR_CODES).toContain(errorMessageKey({ code }));
    }
  });
});

describe('isProblem', () => {
  it('recognizes a transported problem', () => {
    expect(isProblem({ code: 'NETWORK' })).toBe(true);
    expect(isProblem({ message: 'x' })).toBe(false);
    expect(isProblem(null)).toBe(false);
  });
});
