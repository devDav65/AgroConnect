import { beforeEach, describe, expect, it, vi } from 'vitest';

// Le backend est simulé : on vérifie ce que les actions serveur lui envoient (ou non).
const post = vi.fn();
vi.mock('server-only', () => ({}));
vi.mock('next/cache', () => ({ revalidatePath: vi.fn() }));
vi.mock('@/lib/admin-session', () => ({
  adminApi: async () => ({ POST: post }),
  problemCode: (_response: Response, error: { code?: string } | undefined) =>
    error?.code ?? 'UNKNOWN',
}));

const { approveVerificationAction, rejectVerificationAction } =
  await import('@/app/(app)/verifications/actions');
const { moderateReportAction } = await import('@/app/(app)/reports/actions');
const { closeDisputeAction } = await import('@/app/(app)/disputes/actions');

const ID = '0193a1b2-c3d4-7e5f-8a9b-0c1d2e3f4a5b';
const invalid = { ok: false, code: 'VALIDATION_FAILED' };
const ok = () => ({ data: {}, response: new Response(null, { status: 200 }) });

beforeEach(() => {
  post.mockReset();
  post.mockImplementation(async () => ok());
});

describe('moderation server actions', () => {
  it('reject an invalid id, reason or action without calling the backend', async () => {
    expect(await approveVerificationAction('../users')).toEqual(invalid);
    expect(await rejectVerificationAction(ID, { reason: ' x ' })).toEqual(invalid);
    expect(await rejectVerificationAction(ID, { reason: 'x'.repeat(301) })).toEqual(invalid);
    expect(await moderateReportAction(ID, 'listing-removal', { reason: '' })).toEqual(invalid);
    expect(await moderateReportAction(ID, 'user-suspension', { reason: 'ok' })).toEqual(invalid);
    expect(
      await moderateReportAction(ID, 'delete-everything' as never, { reason: 'Fraude' }),
    ).toEqual(invalid);
    expect(await closeDisputeAction(ID, 'resolution', { reason: '  ' })).toEqual(invalid);
    expect(await closeDisputeAction(ID, 'refund' as never, { reason: 'Accord' })).toEqual(invalid);
    expect(post).not.toHaveBeenCalled();
  });

  it('send the trimmed reason, note or conclusion to the right endpoint', async () => {
    await rejectVerificationAction(ID, { reason: '  Photo floue  ' });
    expect(post).toHaveBeenLastCalledWith('/api/v1/admin/verifications/{id}/rejection', {
      params: { path: { id: ID } },
      body: { reason: 'Photo floue' },
    });

    await moderateReportAction(ID, 'dismissal', { reason: '' });
    expect(post).toHaveBeenLastCalledWith('/api/v1/admin/reports/{id}/dismissal', {
      params: { path: { id: ID } },
      body: { note: undefined },
    });

    await moderateReportAction(ID, 'message-hiding', { reason: 'Insultes' });
    expect(post).toHaveBeenLastCalledWith('/api/v1/admin/reports/{id}/message-hiding', {
      params: { path: { id: ID } },
      body: { reason: 'Insultes' },
    });

    await closeDisputeAction(ID, 'rejection', { reason: 'Livraison prouvée' });
    expect(post).toHaveBeenLastCalledWith('/api/v1/admin/disputes/{id}/rejection', {
      params: { path: { id: ID } },
      body: { conclusion: 'Livraison prouvée' },
    });
  });

  it('pass the backend refusal through as a business code', async () => {
    post.mockImplementation(async () => ({
      error: { code: 'ACCESS_DENIED' },
      response: new Response(null, { status: 403 }),
    }));
    expect(await approveVerificationAction(ID)).toEqual({ ok: false, code: 'ACCESS_DENIED' });
    expect(await closeDisputeAction(ID, 'resolution', { reason: 'Accord trouvé' })).toEqual({
      ok: false,
      code: 'ACCESS_DENIED',
    });
  });
});
