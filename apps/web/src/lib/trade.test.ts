import { NextRequest } from 'next/server';
import { describe, expect, it, vi } from 'vitest';
import { POST as accept } from '@/app/api/me/negotiations/[id]/accept/route';
import { POST as counter } from '@/app/api/me/negotiations/[id]/offers/route';
import { POST as open } from '@/app/api/me/negotiations/route';
import { POST as act } from '@/app/api/me/orders/[id]/[action]/route';
import { parseNegotiationStatus } from './trade';

vi.mock('next/headers', () => ({ cookies: vi.fn(), headers: vi.fn() }));

const ORIGIN = 'http://localhost:3000';
const ID = '0196f5a2-6c1e-7a1b-9c3d-4e5f60718293';
const OFFER = { quantity: '20', unitPriceXof: 23000 };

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

describe('parseNegotiationStatus', () => {
  it('keeps known statuses only', () => {
    expect(parseNegotiationStatus('AGREED')).toBe('AGREED');
    expect(parseNegotiationStatus('agreed')).toBeNull();
    expect(parseNegotiationStatus(['OPEN'])).toBeNull();
    expect(parseNegotiationStatus(undefined)).toBeNull();
  });
});

describe('trade route handlers', () => {
  it('reject a foreign or missing origin', async () => {
    const foreign = await accept(
      post(
        `${ORIGIN}/api/me/negotiations/${ID}/accept`,
        { offerId: ID, version: 0 },
        'https://evil.example',
      ),
      { params: Promise.resolve({ id: ID }) },
    );
    expect(foreign.status).toBe(403);
    const missing = await act(post(`${ORIGIN}/api/me/orders/${ID}/deliver`, { version: 0 }, null), {
      params: Promise.resolve({ id: ID, action: 'deliver' }),
    });
    expect(missing.status).toBe(403);
  });

  it('validate bodies before calling the backend', async () => {
    const noKey = await open(
      post(`${ORIGIN}/api/me/negotiations`, { id: ID, purchaseRequestId: ID, offer: OFFER }),
      undefined,
    );
    expect(noKey.status).toBe(400);
    const decimalPrice = await counter(
      post(`${ORIGIN}/api/me/negotiations/${ID}/offers`, {
        idempotencyKey: ID,
        offer: { quantity: '1', unitPriceXof: 1.5 },
        version: 0,
      }),
      { params: Promise.resolve({ id: ID }) },
    );
    expect(decimalPrice.status).toBe(400);
    const longReason = await act(
      post(`${ORIGIN}/api/me/orders/${ID}/cancel`, { version: 0, reason: 'x'.repeat(301) }),
      { params: Promise.resolve({ id: ID, action: 'cancel' }) },
    );
    expect(longReason.status).toBe(400);
  });

  it('answer an unknown order action or id like an unknown order', async () => {
    for (const params of [
      { id: ID, action: 'refund' },
      { id: 'not-a-uuid', action: 'deliver' },
    ]) {
      const response = await act(post(`${ORIGIN}/api/me/orders/x/y`, { version: 0 }), {
        params: Promise.resolve(params),
      });
      expect(response.status).toBe(404);
      expect(await response.json()).toEqual({ ok: false, problem: { code: 'ORDER_NOT_FOUND' } });
    }
  });

  it('answer an invalid negotiation id like an unknown negotiation', async () => {
    const response = await accept(
      post(`${ORIGIN}/api/me/negotiations/x/accept`, { offerId: ID, version: 0 }),
      { params: Promise.resolve({ id: 'x' }) },
    );
    expect(response.status).toBe(404);
    expect(await response.json()).toEqual({
      ok: false,
      problem: { code: 'NEGOTIATION_NOT_FOUND' },
    });
  });
});
