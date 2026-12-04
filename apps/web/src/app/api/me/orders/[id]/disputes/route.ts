import { disputeSchema } from '@agriconnect/shared';
import { z } from 'zod';
import { fromBackend, mutation, okResponse, problemResponse, requestContext } from '@/lib/bff';

const params = z.object({ id: z.uuid() });

/** Ouverture d'un litige sur une commande (médiation par le support). */
export const POST = mutation(
  disputeSchema,
  async (request, body, context: RouteContext<'/api/me/orders/[id]/disputes'>) => {
    const parsed = params.safeParse(await context.params);
    if (!parsed.success) return problemResponse({ code: 'ORDER_NOT_FOUND' }, 404);
    return fromBackend(
      await requestContext(request)
        .api()
        .POST('/api/v1/orders/{orderId}/disputes', {
          params: { path: { orderId: parsed.data.id } },
          body: { description: body.description },
        }),
      (dispute) => okResponse({ id: dispute.id }, { status: 201 }),
    );
  },
);
