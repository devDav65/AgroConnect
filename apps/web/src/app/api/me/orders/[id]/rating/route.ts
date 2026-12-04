import { ratingRequestBody, ratingSchema } from '@agriconnect/shared';
import { z } from 'zod';
import { fromBackend, mutation, okResponse, problemResponse, requestContext } from '@/lib/bff';

const params = z.object({ id: z.uuid() });

/** Évaluation d'une commande terminée (une seule fois, à l'aveugle). */
export const POST = mutation(
  ratingSchema,
  async (request, body, context: RouteContext<'/api/me/orders/[id]/rating'>) => {
    const parsed = params.safeParse(await context.params);
    if (!parsed.success) return problemResponse({ code: 'ORDER_NOT_FOUND' }, 404);
    return fromBackend(
      await requestContext(request)
        .api()
        .POST('/api/v1/orders/{orderId}/rating', {
          params: { path: { orderId: parsed.data.id } },
          body: ratingRequestBody(body),
        }),
      (ratings) => okResponse(ratings, { status: 201 }),
    );
  },
);
