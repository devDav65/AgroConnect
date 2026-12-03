import { NextRequest } from 'next/server';
import { describe, expect, it, vi } from 'vitest';
import { z } from 'zod';
import { fromBackend, mutation, okResponse, problemResponse } from './bff';
import { jwtExpiresAt, needsRefresh } from './jwt';
import { allowedOrigins, isOriginAllowed } from './origin';
import { createRefreshDeduplicator } from './refresh';
import {
  ACCESS_COOKIE,
  DEVICE_COOKIE,
  REFRESH_COOKIE,
  clearedSessionCookies,
  deviceCookie,
  tokenCookies,
  validDeviceId,
} from './session-cookies';

const ORIGINS = ['http://localhost:3000'];

function post(headers: Record<string, string>, body: unknown = {}) {
  return new NextRequest('http://localhost:3000/api/auth/login', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', ...headers },
    body: JSON.stringify(body),
  });
}

describe('Origin check', () => {
  it('accepts an allowed origin and safe methods', () => {
    expect(isOriginAllowed(post({ Origin: 'http://localhost:3000' }), ORIGINS)).toBe(true);
    expect(isOriginAllowed({ method: 'GET', headers: new Headers() }, ORIGINS)).toBe(true);
  });

  it.each([
    ['missing', {}],
    ['foreign', { Origin: 'https://evil.example' }],
    ['opaque', { Origin: 'null' }],
    ['other port', { Origin: 'http://localhost:3001' }],
  ])('rejects a %s origin on a state-changing request', (_, headers) => {
    expect(isOriginAllowed(post(headers), ORIGINS)).toBe(false);
  });

  it('reads the allow list from WEB_ALLOWED_ORIGINS', () => {
    expect(allowedOrigins(' https://agriconnect.tg/ , https://www.agriconnect.tg ')).toEqual([
      'https://agriconnect.tg',
      'https://www.agriconnect.tg',
    ]);
    expect(allowedOrigins(undefined)).toEqual(['http://localhost:3000']);
  });

  it('a mutation handler refuses a foreign origin before doing anything', async () => {
    const handler = vi.fn();
    const route = mutation(null, handler);
    const response = await route(post({ Origin: 'https://evil.example' }), {});
    expect(response.status).toBe(403);
    expect(await response.json()).toEqual({ ok: false, problem: { code: 'ORIGIN_REJECTED' } });
    expect(handler).not.toHaveBeenCalled();
  });

  it('a mutation handler validates the body with zod', async () => {
    const handler = vi.fn();
    const route = mutation(z.object({ phone: z.string().min(3) }), handler);
    const response = await route(post({ Origin: 'http://localhost:3000' }, { phone: '' }), {});
    expect(response.status).toBe(400);
    expect((await response.json()).problem.code).toBe('VALIDATION_FAILED');
    expect(handler).not.toHaveBeenCalled();
  });

  it('a backend outage becomes NETWORK', async () => {
    const route = mutation(null, async () => {
      throw new TypeError('fetch failed');
    });
    const response = await route(post({ Origin: 'http://localhost:3000' }), {});
    expect(response.status).toBe(502);
    expect((await response.json()).problem).toEqual({ code: 'NETWORK' });
  });
});

describe('backend errors', () => {
  it('keep only the business code and useful details, never the raw message', async () => {
    const response = fromBackend(
      {
        error: {
          code: 'OTP_INVALID',
          detail: 'Internal detail',
          title: 'Bad Request',
          remainingAttempts: 2,
          instance: '/api/v1/auth/register',
        },
        response: new Response(null, { status: 400 }),
      },
      () => okResponse(null),
    );
    expect(response.status).toBe(400);
    expect(await response.json()).toEqual({
      ok: false,
      problem: { code: 'OTP_INVALID', remainingAttempts: 2 },
    });
  });

  it('a 5xx without a code becomes INTERNAL_ERROR', async () => {
    const response = fromBackend(
      { error: '<html>boom</html>', response: new Response(null, { status: 503 }) },
      () => okResponse(null),
    );
    expect((await response.json()).problem).toEqual({ code: 'INTERNAL_ERROR' });
  });

  it('problemResponse drops unknown fields', async () => {
    const response = problemResponse({ code: 'X', status: 418, extra: 'secret' } as never);
    expect(await response.json()).toEqual({ ok: false, problem: { code: 'X' } });
  });
});

const jwt = (payload: object) =>
  `header.${Buffer.from(JSON.stringify(payload)).toString('base64url')}.signature`;

describe('jwt', () => {
  it('reads the expiry and decides when to refresh', () => {
    const now = 1_700_000_000_000;
    expect(jwtExpiresAt(jwt({ exp: 1_700_000_000 }))).toBe(now);
    expect(needsRefresh(undefined, now)).toBe(true);
    expect(needsRefresh(jwt({ exp: now / 1000 + 20 }), now)).toBe(true);
    expect(needsRefresh(jwt({ exp: now / 1000 + 300 }), now)).toBe(false);
  });
});

describe('refresh deduplication', () => {
  it('exchanges a refresh token only once for concurrent requests, with the deviceId', async () => {
    const refresh = vi.fn(async (token: string) => ({
      accessToken: `new-${token}`,
      refreshToken: 'next',
    }));
    const once = createRefreshDeduplicator(refresh, 10_000);
    const device = '0193a5e2-7c1d-7b3e-9f20-4a6c2d8e1f05';

    const [a, b] = await Promise.all([once('rt-1', device, 0), once('rt-1', device, 5)]);

    expect(refresh).toHaveBeenCalledTimes(1);
    expect(refresh).toHaveBeenCalledWith('rt-1', device);
    expect(a).toEqual(b);
  });

  it('turns failures into null and forgets them after the keep period', async () => {
    const refresh = vi.fn(async () => {
      throw new Error('network');
    });
    const once = createRefreshDeduplicator(refresh, 1_000);
    expect(await once('rt', undefined, 0)).toBeNull();
    await once('rt', undefined, 2_000);
    expect(refresh).toHaveBeenCalledTimes(2);
  });
});

describe('session cookies', () => {
  it('are httpOnly, Secure, SameSite=Strict, host-only and expire with the tokens', () => {
    const now = Date.parse('2026-12-03T10:00:00Z');
    const [access, refresh] = tokenCookies(
      {
        accessToken: 'at',
        accessTokenExpiresAt: '2026-12-03T10:15:00Z',
        refreshToken: 'rt',
        refreshTokenExpiresAt: '2027-01-02T10:00:00Z',
      },
      now,
    );
    for (const cookie of [access, refresh, deviceCookie('x')]) {
      expect(cookie).toMatchObject({ httpOnly: true, secure: true, sameSite: 'strict', path: '/' });
      expect(cookie?.name.startsWith('__Host-')).toBe(true);
    }
    expect(access).toMatchObject({ name: ACCESS_COOKIE, value: 'at', maxAge: 900 });
    expect(refresh).toMatchObject({ name: REFRESH_COOKIE, value: 'rt', maxAge: 30 * 24 * 3600 });
    expect(deviceCookie('x').name).toBe(DEVICE_COOKIE);
  });

  it('are cleared with the same attributes, otherwise browsers ignore the deletion', () => {
    for (const cookie of clearedSessionCookies()) {
      expect(cookie).toMatchObject({
        value: '',
        maxAge: 0,
        secure: true,
        path: '/',
        httpOnly: true,
      });
    }
    expect(clearedSessionCookies().map((c) => c.name)).toEqual([ACCESS_COOKIE, REFRESH_COOKIE]);
  });

  it('accept only a UUID as deviceId', () => {
    expect(validDeviceId('0193a5e2-7c1d-7b3e-9f20-4a6c2d8e1f05')).toBeDefined();
    expect(validDeviceId('not-a-uuid')).toBeUndefined();
    expect(validDeviceId(undefined)).toBeUndefined();
  });
});
