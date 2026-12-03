import { z } from 'zod';
import { fromBackend, mutation, okResponse, problemResponse, requestContext } from '@/lib/bff';
import { version } from '../../offer-fields';

/** Accepter la dernière offre de l'autre partie : renvoie la commande créée. */
export const POST = mutation(
  z.object({ offerId: z.uuid(), version }),
  async (request, body, context: RouteContext<'/api/me/negotiations/[id]/accept'>) => {
    const id = z.uuid().safeParse((await context.params).id);
    if (!id.success) return problemResponse({ code: 'NEGOTIATION_NOT_FOUND' }, 404);
    return fromBackend(
      await requestContext(request)
        .api()
        .POST('/api/v1/negotiations/{id}/accept', {
          params: { path: { id: id.data } },
          body: { offerId: body.offerId, version: body.version },
        }),
      (order) => okResponse(order, { status: 201 }),
    );
  },
);
