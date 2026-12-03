import { describe, expect, it, vi } from 'vitest';
import { jwtExpiresAt, needsRefresh } from './jwt';
import { createRefreshDeduplicator } from './refresh';
import {
  ACCESS_COOKIE,
  REFRESH_COOKIE,
  SESSION_MAX_AGE_SECONDS,
  tokenCookies,
} from './session-cookies';

const jwt = (payload: object) =>
  `header.${Buffer.from(JSON.stringify(payload)).toString('base64url')}.signature`;

describe('jwt', () => {
  it('reads the expiry without verifying the signature', () => {
    expect(jwtExpiresAt(jwt({ exp: 1_700_000_000 }))).toBe(1_700_000_000_000);
    expect(jwtExpiresAt('not-a-jwt')).toBeNull();
    expect(jwtExpiresAt(jwt({ sub: 'x' }))).toBeNull();
  });

  it('refreshes when the token is missing, unreadable or about to expire', () => {
    const now = 1_700_000_000_000;
    expect(needsRefresh(undefined, now)).toBe(true);
    expect(needsRefresh('garbage', now)).toBe(true);
    expect(needsRefresh(jwt({ exp: now / 1000 + 20 }), now)).toBe(true);
    expect(needsRefresh(jwt({ exp: now / 1000 + 300 }), now)).toBe(false);
  });
});

describe('refresh deduplication', () => {
  it('exchanges a refresh token only once for concurrent requests', async () => {
    const refresh = vi.fn(async (token: string) => ({
      accessToken: `new-${token}`,
      refreshToken: 'next',
    }));
    const once = createRefreshDeduplicator(refresh, 10_000);

    const [a, b] = await Promise.all([once('rt-1', 0), once('rt-1', 5)]);
    const later = await once('rt-1', 9_000);

    expect(refresh).toHaveBeenCalledTimes(1);
    expect(a).toEqual(b);
    expect(later).toEqual(a);
  });

  it('forgets results after the keep period and turns failures into null', async () => {
    const refresh = vi.fn(async () => {
      throw new Error('network');
    });
    const once = createRefreshDeduplicator(refresh, 1_000);

    expect(await once('rt', 0)).toBeNull();
    await once('rt', 2_000);
    expect(refresh).toHaveBeenCalledTimes(2);
  });
});

describe('session cookies', () => {
  it('are httpOnly, Secure, SameSite=Strict, host-only and expire with the tokens', () => {
    const now = Date.parse('2026-12-03T10:00:00Z');
    const [access, refresh] = tokenCookies(
      { accessToken: 'at', accessTokenExpiresAt: '2026-12-03T10:10:00Z', refreshToken: 'rt' },
      now,
    );
    for (const cookie of [access, refresh]) {
      expect(cookie).toMatchObject({ httpOnly: true, secure: true, sameSite: 'strict', path: '/' });
      expect(cookie.name.startsWith('__Host-')).toBe(true);
    }
    expect(access).toMatchObject({ name: ACCESS_COOKIE, value: 'at', maxAge: 600 });
    expect(refresh).toMatchObject({
      name: REFRESH_COOKIE,
      value: 'rt',
      maxAge: SESSION_MAX_AGE_SECONDS,
    });
  });
});
