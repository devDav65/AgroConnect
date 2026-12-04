import { NOTIFICATION_TYPES } from '@agriconnect/shared';
import { NextRequest } from 'next/server';
import { describe, expect, it, vi } from 'vitest';
import { POST as send } from '@/app/api/me/conversations/[id]/messages/route';
import { POST as open } from '@/app/api/me/conversations/route';
import { DELETE as remove } from '@/app/api/me/messages/[id]/route';
import { POST as readAll } from '@/app/api/me/notifications/read-all/route';
import fr from '../../messages/fr.json';
import { notificationHref, parsePage } from './notification-target';

vi.mock('next/headers', () => ({ cookies: vi.fn(), headers: vi.fn() }));

const ORIGIN = 'http://localhost:3000';
const ID = '0196f5a2-6c1e-7a1b-9c3d-4e5f60718293';

function request(method: string, url: string, body?: unknown, origin: string | null = ORIGIN) {
  return new NextRequest(url, {
    method,
    headers: {
      ...(origin ? { origin } : {}),
      ...(body === undefined ? {} : { 'content-type': 'application/json' }),
    },
    ...(body === undefined ? {} : { body: JSON.stringify(body) }),
  });
}

describe('notificationHref', () => {
  it('links each subject to its account page', () => {
    expect(notificationHref({ subjectType: 'CONVERSATION', subjectId: ID })).toBe(
      `/account/messages/${ID}`,
    );
    expect(notificationHref({ subjectType: 'PURCHASE_REQUEST', subjectId: ID })).toBe(
      `/account/requests/${ID}`,
    );
    expect(notificationHref({ subjectType: 'ORDER', subjectId: '../x' })).toBeNull();
    expect(notificationHref({ subjectType: 'OTHER', subjectId: ID })).toBeNull();
  });

  it('links trust notifications (verification, dispute) and nothing for a removed listing', () => {
    expect(notificationHref({ subjectType: 'ACCOUNT', subjectId: ID })).toBe(
      '/account/verification',
    );
    expect(notificationHref({ subjectType: 'DISPUTE', subjectId: ID })).toBe(
      `/account/disputes/${ID}`,
    );
    expect(notificationHref({ subjectType: 'LISTING', subjectId: ID })).toBeNull();
  });
});

describe('parsePage', () => {
  it('reads a small non-negative page number', () => {
    expect(parsePage('2')).toBe(2);
    expect(parsePage('-1')).toBe(0);
    expect(parsePage(['1'])).toBe(0);
    expect(parsePage('99999')).toBe(0);
  });
});

describe('notification texts', () => {
  it('has a French text for every notification type', () => {
    const types = fr.Notifications.types as Record<string, string>;
    for (const type of NOTIFICATION_TYPES) expect(types[type]).toBeTruthy();
  });
});

describe('messaging route handlers', () => {
  it('reject a foreign or missing origin', async () => {
    const foreign = await readAll(
      request('POST', `${ORIGIN}/api/me/notifications/read-all`, undefined, 'https://evil.example'),
      undefined,
    );
    expect(foreign.status).toBe(403);
    const missing = await remove(
      request('DELETE', `${ORIGIN}/api/me/messages/${ID}`, undefined, null),
      {
        params: Promise.resolve({ id: ID }),
      },
    );
    expect(missing.status).toBe(403);
  });

  it('validate bodies and ids before calling the backend', async () => {
    const blank = await send(
      request('POST', `${ORIGIN}/api/me/conversations/${ID}/messages`, {
        idempotencyKey: ID,
        body: '   ',
      }),
      { params: Promise.resolve({ id: ID }) },
    );
    expect(blank.status).toBe(400);
    const noKey = await send(
      request('POST', `${ORIGIN}/api/me/conversations/${ID}/messages`, { body: 'Bonjour' }),
      { params: Promise.resolve({ id: ID }) },
    );
    expect(noKey.status).toBe(400);
    const badRequestId = await open(
      request('POST', `${ORIGIN}/api/me/conversations`, { purchaseRequestId: 'x' }),
      undefined,
    );
    expect(badRequestId.status).toBe(400);
    const badId = await send(
      request('POST', `${ORIGIN}/api/me/conversations/x/messages`, {
        idempotencyKey: ID,
        body: 'Bonjour',
      }),
      { params: Promise.resolve({ id: 'not-a-uuid' }) },
    );
    expect(badId.status).toBe(404);
    expect(await badId.json()).toEqual({
      ok: false,
      problem: { code: 'CONVERSATION_NOT_FOUND' },
    });
  });
});
