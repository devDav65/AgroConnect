import { z } from 'zod';
import { fromBackend, mutation, okResponse, problemResponse, requestContext } from '@/lib/bff';

export const POST = mutation(
  null,
  async (request, _body, context: RouteContext<'/api/me/notifications/[id]/read'>) => {
    const id = z.uuid().safeParse((await context.params).id);
    if (!id.success) return problemResponse({ code: 'NOT_FOUND' }, 404);
    return fromBackend(
      await requestContext(request)
        .api()
        .POST('/api/v1/me/notifications/{id}/read', { params: { path: { id: id.data } } }),
      () => okResponse(null),
    );
  },
);
