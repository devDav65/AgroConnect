import { z } from 'zod';
import { fromBackend, mutation, okResponse, problemResponse, requestContext } from '@/lib/bff';

const params = z.object({ id: z.uuid(), action: z.enum(['accept', 'decline', 'cancel']) });

export const POST = mutation(
  null,
  async (request, _body, context: RouteContext<'/api/me/purchase-requests/[id]/[action]'>) => {
    const parsed = params.safeParse(await context.params);
    // Identifiant ou action invalide : même réponse qu'une demande inconnue.
    if (!parsed.success) return problemResponse({ code: 'PURCHASE_REQUEST_NOT_FOUND' }, 404);
    const { id, action } = parsed.data;
    const api = requestContext(request).api();
    const path = { params: { path: { id } } };
    const result =
      action === 'accept'
        ? await api.POST('/api/v1/purchase-requests/{id}/accept', path)
        : action === 'decline'
          ? await api.POST('/api/v1/purchase-requests/{id}/decline', path)
          : await api.POST('/api/v1/purchase-requests/{id}/cancel', path);
    return fromBackend(result, (updated) => okResponse(updated));
  },
);
