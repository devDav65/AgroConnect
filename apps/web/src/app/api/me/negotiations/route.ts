import { z } from 'zod';
import { fromBackend, mutation, okResponse, requestContext } from '@/lib/bff';
import { offerFields } from './offer-fields';

const openSchema = z.object({
  id: z.uuid(),
  idempotencyKey: z.uuid(),
  purchaseRequestId: z.uuid(),
  listingId: z.uuid().optional(),
  offer: offerFields,
});

export const POST = mutation(openSchema, async (request, body) =>
  fromBackend(
    await requestContext(request)
      .api()
      .POST('/api/v1/negotiations', {
        params: { header: { 'Idempotency-Key': body.idempotencyKey } },
        body: {
          id: body.id,
          purchaseRequestId: body.purchaseRequestId,
          ...(body.listingId ? { listingId: body.listingId } : {}),
          offer: body.offer,
        },
      }),
    (created) => okResponse(created, { status: 201 }),
  ),
);
