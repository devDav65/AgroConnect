import { NextRequest } from 'next/server';
import { beforeEach, describe, expect, it, vi } from 'vitest';

const POST_BACKEND = vi.fn();
vi.mock('@/lib/backend', () => ({ backendClient: () => ({ POST: POST_BACKEND }) }));

const { POST } = await import('./route');

const TARGET = '0190a6f2-0000-7000-8000-000000000001';

function request(body: unknown, origin = 'http://localhost:3000') {
  return new NextRequest('http://localhost:3000/api/me/reports', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', Origin: origin },
    body: JSON.stringify(body),
  });
}

beforeEach(() => POST_BACKEND.mockReset());

describe('POST /api/me/reports', () => {
  it('forwards a report without an empty comment', async () => {
    POST_BACKEND.mockResolvedValue({ data: {}, response: new Response(null, { status: 201 }) });
    const response = await POST(
      request({ targetType: 'LISTING', targetId: TARGET, reason: 'FRAUD', comment: '  ' }),
      {},
    );
    expect(response.status).toBe(201);
    expect(POST_BACKEND).toHaveBeenCalledWith('/api/v1/reports', {
      body: { targetType: 'LISTING', targetId: TARGET, reason: 'FRAUD' },
    });
  });

  it('refuses a foreign origin and an invalid body without calling the backend', async () => {
    const foreign = await POST(
      request(
        { targetType: 'USER', targetId: TARGET, reason: 'SPAM', comment: '' },
        'https://evil.example',
      ),
      {},
    );
    expect(foreign.status).toBe(403);
    const invalid = await POST(
      request({ targetType: 'PURCHASE_REQUEST', targetId: TARGET, reason: 'SPAM', comment: '' }),
      {},
    );
    expect(invalid.status).toBe(400);
    expect(POST_BACKEND).not.toHaveBeenCalled();
  });

  it('returns the business code of a refusal', async () => {
    POST_BACKEND.mockResolvedValue({
      error: { code: 'REPORT_ALREADY_EXISTS', detail: 'interne' },
      response: new Response(null, { status: 409 }),
    });
    const response = await POST(
      request({ targetType: 'MESSAGE', targetId: TARGET, reason: 'ABUSE', comment: '' }),
      {},
    );
    expect(response.status).toBe(409);
    expect(await response.json()).toEqual({
      ok: false,
      problem: { code: 'REPORT_ALREADY_EXISTS' },
    });
  });
});
