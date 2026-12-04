'use server';

import { adminApi } from '@/lib/admin-session';
import { mutate, uuidSchema } from '@/lib/mutation';
import { conclusionSchema, type ActionResult } from '@/lib/schemas';

const invalid = { ok: false, code: 'VALIDATION_FAILED' } as const;

/**
 * Clôt un litige : `resolution` (accord trouvé) ou `rejection` (non fondé), avec une conclusion
 * montrée aux deux parties (3 à 1000 caractères). Journalisé par le backend.
 */
export async function closeDisputeAction(
  disputeId: string,
  outcome: 'resolution' | 'rejection',
  input: { reason: string },
): Promise<ActionResult<unknown>> {
  const id = uuidSchema.safeParse(disputeId);
  const body = conclusionSchema.safeParse(input);
  if (!id.success || !body.success || (outcome !== 'resolution' && outcome !== 'rejection'))
    return invalid;
  const api = await adminApi();
  const request = {
    params: { path: { id: id.data } },
    body: { conclusion: body.data.reason },
  };
  return mutate(
    () =>
      outcome === 'resolution'
        ? api.POST('/api/v1/admin/disputes/{id}/resolution', request)
        : api.POST('/api/v1/admin/disputes/{id}/rejection', request),
    `/disputes/${id.data}`,
  );
}
