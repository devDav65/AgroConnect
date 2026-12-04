import { NextRequest } from 'next/server';
import { beforeEach, describe, expect, it, vi } from 'vitest';

const POST_BACKEND = vi.fn();
vi.mock('@/lib/backend', () => ({ backendClient: () => ({ POST: POST_BACKEND }) }));

const documents = await import('./verification/documents/route');
const verification = await import('./verification/route');
const rating = await import('./orders/[id]/rating/route');
const disputes = await import('./orders/[id]/disputes/route');

const ID = '0190a6f2-0000-7000-8000-000000000001';
const DOC = '0190a6f2-0000-7000-8000-000000000002';

function post(path: string, body: unknown) {
  return new NextRequest(`http://localhost:3000${path}`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', Origin: 'http://localhost:3000' },
    body: JSON.stringify(body),
  });
}
const ok = (data: unknown, status = 201) => ({ data, response: new Response(null, { status }) });
const ctx = (id = ID) => ({ params: Promise.resolve({ id }) });

beforeEach(() => POST_BACKEND.mockReset());

describe('identity verification routes', () => {
  it('asks for a JPEG upload URL and never lets it be cached', async () => {
    POST_BACKEND.mockResolvedValue(
      ok({
        documentId: DOC,
        uploadUrl: 'http://s3/x',
        method: 'PUT',
        headers: { 'Content-Type': 'image/jpeg' },
      }),
    );
    const response = await documents.POST(
      post('/api/me/verification/documents', { sizeBytes: 1234 }),
      {},
    );
    expect(response.status).toBe(201);
    expect(response.headers.get('Cache-Control')).toBe('no-store');
    expect(POST_BACKEND).toHaveBeenCalledWith('/api/v1/me/verification/documents', {
      body: { contentType: 'image/jpeg', sizeBytes: 1234 },
    });
    expect(await response.json()).toEqual({
      ok: true,
      data: {
        documentId: DOC,
        uploadUrl: 'http://s3/x',
        headers: { 'Content-Type': 'image/jpeg' },
      },
    });
  });

  it('refuses a document over 8 MB', async () => {
    const response = await documents.POST(
      post('/api/me/verification/documents', { sizeBytes: 8 * 1024 * 1024 + 1 }),
      {},
    );
    expect(response.status).toBe(400);
    expect(POST_BACKEND).not.toHaveBeenCalled();
  });

  it('requires explicit consent to submit', async () => {
    const refused = await verification.POST(
      post('/api/me/verification', { frontDocumentId: DOC, consent: false }),
      {},
    );
    expect(refused.status).toBe(400);
    POST_BACKEND.mockResolvedValue(ok({ accountStatus: 'PENDING' }));
    const accepted = await verification.POST(
      post('/api/me/verification', { frontDocumentId: DOC, consent: true }),
      {},
    );
    expect(accepted.status).toBe(201);
    expect(POST_BACKEND).toHaveBeenCalledWith('/api/v1/me/verification', {
      body: { frontDocumentId: DOC, consent: true },
    });
  });
});

describe('rating and dispute routes', () => {
  it('rates an order with 1 to 5 stars', async () => {
    POST_BACKEND.mockResolvedValue(ok({ canRate: false }));
    const response = await rating.POST(
      post(`/api/me/orders/${ID}/rating`, { stars: 4, comment: ' ' }),
      ctx(),
    );
    expect(response.status).toBe(201);
    expect(POST_BACKEND).toHaveBeenCalledWith('/api/v1/orders/{orderId}/rating', {
      params: { path: { orderId: ID } },
      body: { stars: 4 },
    });
    const invalid = await rating.POST(
      post(`/api/me/orders/${ID}/rating`, { stars: 6, comment: '' }),
      ctx(),
    );
    expect(invalid.status).toBe(400);
  });

  it('opens a dispute, and treats an invalid order id as unknown', async () => {
    POST_BACKEND.mockResolvedValue(ok({ id: DOC, status: 'OPEN' }));
    const response = await disputes.POST(
      post(`/api/me/orders/${ID}/disputes`, { description: 'Sacs livrés humides.' }),
      ctx(),
    );
    expect(await response.json()).toEqual({ ok: true, data: { id: DOC } });
    const unknown = await disputes.POST(
      post('/api/me/orders/nope/disputes', { description: 'Sacs livrés humides.' }),
      ctx('nope'),
    );
    expect(unknown.status).toBe(404);
    const short = await disputes.POST(
      post(`/api/me/orders/${ID}/disputes`, { description: 'Court' }),
      ctx(),
    );
    expect(short.status).toBe(400);
  });
});
