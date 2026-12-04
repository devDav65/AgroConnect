'use server';

import { adminApi } from '@/lib/admin-session';
import { REPORT_ACTIONS, type ReportAction } from '@/lib/moderation';
import { mutate, uuidSchema } from '@/lib/mutation';
import { dismissalNoteSchema, moderationReasonSchema, type ActionResult } from '@/lib/schemas';
import { oneOf } from '@/lib/format';

const invalid = { ok: false, code: 'VALIDATION_FAILED' } as const;

/**
 * Traite un signalement : classement sans suite (note facultative) ou mesure avec un motif
 * obligatoire (retrait d'annonce, masquage de message, suspension). Journalisé par le backend.
 */
export async function moderateReportAction(
  reportId: string,
  action: ReportAction,
  input: { reason: string },
): Promise<ActionResult<unknown>> {
  const id = uuidSchema.safeParse(reportId);
  const validAction = oneOf(action, REPORT_ACTIONS);
  if (!id.success || !validAction) return invalid;
  const api = await adminApi();
  const path = { params: { path: { id: id.data } } };
  const done = `/reports/${id.data}`;

  if (validAction === 'dismissal') {
    const body = dismissalNoteSchema.safeParse(input);
    if (!body.success) return invalid;
    return mutate(
      () =>
        api.POST('/api/v1/admin/reports/{id}/dismissal', {
          ...path,
          body: { note: body.data.reason || undefined },
        }),
      done,
    );
  }
  const body = moderationReasonSchema.safeParse(input);
  if (!body.success) return invalid;
  const reason = { ...path, body: body.data };
  switch (validAction) {
    case 'listing-removal':
      return mutate(() => api.POST('/api/v1/admin/reports/{id}/listing-removal', reason), done);
    case 'message-hiding':
      return mutate(() => api.POST('/api/v1/admin/reports/{id}/message-hiding', reason), done);
    case 'user-suspension':
      return mutate(() => api.POST('/api/v1/admin/reports/{id}/user-suspension', reason), done);
  }
}
