import { REPORT_COMMENT_MAX_LENGTH, reportRequestBody, REPORT_REASONS } from '@agriconnect/shared';
import { z } from 'zod';
import { fromBackend, mutation, okResponse, requestContext } from '@/lib/bff';

const reportBody = z.object({
  targetType: z.enum(['LISTING', 'MESSAGE', 'USER']),
  targetId: z.uuid(),
  reason: z.enum(REPORT_REASONS),
  comment: z.string().trim().max(REPORT_COMMENT_MAX_LENGTH),
});

/** Signalement d'une annonce, d'un message ou d'un compte. */
export const POST = mutation(reportBody, async (request, body) =>
  fromBackend(
    await requestContext(request)
      .api()
      .POST('/api/v1/reports', {
        body: reportRequestBody(body.targetType, body.targetId, body),
      }),
    () => okResponse(null, { status: 201 }),
  ),
);
