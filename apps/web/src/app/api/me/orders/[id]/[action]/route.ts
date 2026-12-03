import { z } from 'zod';
import { fromBackend, mutation, okResponse, problemResponse, requestContext } from '@/lib/bff';

const params = z.object({
  id: z.uuid(),
  action: z.enum(['deliver', 'receive', 'declare-payment', 'confirm-payment', 'cancel']),
});
const bodySchema = z.object({
  version: z.number().int().nonnegative(),
  reason: z.string().max(300).optional(),
});

export const POST = mutation(
  bodySchema,
  async (request, body, context: RouteContext<'/api/me/orders/[id]/[action]'>) => {
    const parsed = params.safeParse(await context.params);
    // Identifiant ou action invalide : même réponse qu'une commande inconnue.
    if (!parsed.success) return problemResponse({ code: 'ORDER_NOT_FOUND' }, 404);
    const { id, action } = parsed.data;
    const api = requestContext(request).api();
    const path = { params: { path: { id } } };
    const versioned = { ...path, body: { version: body.version } };
    let result;
    switch (action) {
      case 'deliver':
        result = await api.POST('/api/v1/orders/{id}/deliver', versioned);
        break;
      case 'receive':
        result = await api.POST('/api/v1/orders/{id}/receive', versioned);
        break;
      case 'declare-payment':
        result = await api.POST('/api/v1/orders/{id}/declare-payment', versioned);
        break;
      case 'confirm-payment':
        result = await api.POST('/api/v1/orders/{id}/confirm-payment', versioned);
        break;
      case 'cancel':
        result = await api.POST('/api/v1/orders/{id}/cancel', {
          ...path,
          body: { version: body.version, reason: body.reason ?? '' },
        });
        break;
    }
    return fromBackend(result, (updated) => okResponse(updated));
  },
);
