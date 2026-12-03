import { NextRequest } from 'next/server';
import { describe, expect, it, vi } from 'vitest';
import { POST as act } from '@/app/api/me/purchase-requests/[id]/[action]/route';
import { POST as create } from '@/app/api/me/purchase-requests/route';
import { availableActions, type PurchaseRequest } from './purchase-requests';

vi.mock('next/headers', () => ({ cookies: vi.fn(), headers: vi.fn() }));

const ORIGIN = 'http://localhost:3000';
const ID = '0196f5a2-6c1e-7a1b-9c3d-4e5f60718293';

function post(url: string, body?: unknown, origin: string | null = ORIGIN) {
  return new NextRequest(url, {
    method: 'POST',
    headers: {
      ...(origin ? { origin } : {}),
      ...(body === undefined ? {} : { 'content-type': 'application/json' }),
    },
    ...(body === undefined ? {} : { body: JSON.stringify(body) }),
  });
}

function request(overrides: Partial<PurchaseRequest>): PurchaseRequest {
  return { id: ID, kind: 'TARGETED', status: 'PENDING', viewerRole: 'BUYER', ...overrides };
}

describe('availableActions', () => {
  it('follows the viewer role and the status', () => {
    expect(availableActions(request({ viewerRole: 'SELLER' }))).toEqual(['accept', 'decline']);
    expect(availableActions(request({}))).toEqual(['cancel']);
    expect(availableActions(request({ kind: 'OPEN', status: 'OPEN' }))).toEqual(['cancel']);
    expect(availableActions(request({ status: 'ACCEPTED' }))).toEqual([]);
    expect(
      availableActions(request({ kind: 'OPEN', status: 'OPEN', viewerRole: 'PRODUCER' })),
    ).toEqual([]);
  });
});

describe('purchase request route handlers', () => {
  it('reject a foreign origin', async () => {
    const response = await act(
      post(`${ORIGIN}/api/me/purchase-requests/${ID}/accept`, undefined, 'https://evil.example'),
      {
        params: Promise.resolve({ id: ID, action: 'accept' }),
      },
    );
    expect(response.status).toBe(403);
  });

  it('answer an unknown action or id like an unknown request', async () => {
    for (const params of [
      { id: ID, action: 'delete' },
      { id: 'not-a-uuid', action: 'accept' },
    ]) {
      const response = await act(post(`${ORIGIN}/api/me/purchase-requests/x/y`), {
        params: Promise.resolve(params),
      });
      expect(response.status).toBe(404);
      expect(await response.json()).toEqual({
        ok: false,
        problem: { code: 'PURCHASE_REQUEST_NOT_FOUND' },
      });
    }
  });

  it('validate the creation body', async () => {
    const response = await create(
      post(`${ORIGIN}/api/me/purchase-requests`, { id: ID, request: { quantity: '1' } }),
      undefined,
    );
    expect(response.status).toBe(400);
  });
});
