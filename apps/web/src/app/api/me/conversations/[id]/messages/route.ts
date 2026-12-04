import { MESSAGE_BODY_MAX_LENGTH } from '@agriconnect/shared';
import { z } from 'zod';
import { fromBackend, mutation, okResponse, problemResponse, requestContext } from '@/lib/bff';

const sendSchema = z.object({
  idempotencyKey: z.uuid(),
  body: z.string().trim().min(1).max(MESSAGE_BODY_MAX_LENGTH),
});

export const POST = mutation(
  sendSchema,
  async (request, body, context: RouteContext<'/api/me/conversations/[id]/messages'>) => {
    const id = z.uuid().safeParse((await context.params).id);
    if (!id.success) return problemResponse({ code: 'CONVERSATION_NOT_FOUND' }, 404);
    return fromBackend(
      await requestContext(request)
        .api()
        .POST('/api/v1/conversations/{id}/messages', {
          params: { path: { id: id.data }, header: { 'Idempotency-Key': body.idempotencyKey } },
          body: { body: body.body },
        }),
      (message) => okResponse(message, { status: 201 }),
    );
  },
);
