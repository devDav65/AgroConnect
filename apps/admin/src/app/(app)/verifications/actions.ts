'use server';

import { adminApi } from '@/lib/admin-session';
import { mutate, uuidSchema } from '@/lib/mutation';
import { moderationReasonSchema, type ActionResult } from '@/lib/schemas';

const invalid = { ok: false, code: 'VALIDATION_FAILED' } as const;

/** Valide la demande (compte `VERIFIED`) ; journalisée par le backend. */
export async function approveVerificationAction(
  verificationId: string,
): Promise<ActionResult<unknown>> {
  const id = uuidSchema.safeParse(verificationId);
  if (!id.success) return invalid;
  const api = await adminApi();
  return mutate(
    () =>
      api.POST('/api/v1/admin/verifications/{id}/approval', { params: { path: { id: id.data } } }),
    `/verifications/${id.data}`,
  );
}

/** Refuse la demande avec un motif montré à l'utilisateur (3 à 300 caractères). */
export async function rejectVerificationAction(
  verificationId: string,
  input: { reason: string },
): Promise<ActionResult<unknown>> {
  const id = uuidSchema.safeParse(verificationId);
  const body = moderationReasonSchema.safeParse(input);
  if (!id.success || !body.success) return invalid;
  const api = await adminApi();
  return mutate(
    () =>
      api.POST('/api/v1/admin/verifications/{id}/rejection', {
        params: { path: { id: id.data } },
        body: body.data,
      }),
    `/verifications/${id.data}`,
  );
}
