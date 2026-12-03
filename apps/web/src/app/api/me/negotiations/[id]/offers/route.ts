import { z } from 'zod';
import { fromBackend, mutation, okResponse, problemResponse, requestContext } from '@/lib/bff';
import { offerFields, version } from '../../offer-fields';

const counterSchema = z.object({ idempotencyKey: z.uuid(), offer: offerFields, version });

export const POST = mutation(
  counterSchema,
  async (request, body, context: RouteContext<'/api/me/negotiations/[id]/offers'>) => {
    const id = z.uuid().safeParse((await context.params).id);
    if (!id.success) return problemResponse({ code: 'NEGOTIATION_NOT_FOUND' }, 404);
    return fromBackend(
      await requestContext(request)
        .api()
        .POST('/api/v1/negotiations/{id}/offers', {
          params: { path: { id: id.data }, header: { 'Idempotency-Key': body.idempotencyKey } },
          body: { offer: body.offer, version: body.version },
        }),
      (updated) => okResponse(updated, { status: 201 }),
    );
  },
);
