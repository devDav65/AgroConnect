import { z } from 'zod';
import { fromBackend, mutation, okResponse, requestContext } from '@/lib/bff';

const code = z.string().regex(/^[A-Z][A-Z0-9_]{0,47}$/);

/** Corps envoyé par le formulaire ; le backend reste seul juge des règles métier. */
const createSchema = z.object({
  id: z.uuid(),
  idempotencyKey: z.uuid(),
  request: z.object({
    listingId: z.uuid().optional(),
    productCode: code.optional(),
    regionCode: code.optional(),
    quantity: z.string().max(16),
    unitCode: code,
    proposedPriceXof: z.number().int().positive().optional(),
    neededBy: z.iso.date().optional(),
    message: z.string().max(500).optional(),
  }),
});

export const POST = mutation(createSchema, async (request, body) =>
  fromBackend(
    await requestContext(request)
      .api()
      .POST('/api/v1/purchase-requests', {
        params: { header: { 'Idempotency-Key': body.idempotencyKey } },
        body: { id: body.id, request: body.request },
      }),
    (created) => okResponse(created, { status: 201 }),
  ),
);
