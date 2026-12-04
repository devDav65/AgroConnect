import { z } from 'zod';
import { fromBackend, mutation, okResponse, problemResponse, requestContext } from '@/lib/bff';

/** Suppression de son propre message. */
export const DELETE = mutation(
  null,
  async (request, _body, context: RouteContext<'/api/me/messages/[id]'>) => {
    const id = z.uuid().safeParse((await context.params).id);
    if (!id.success) return problemResponse({ code: 'MESSAGE_NOT_FOUND' }, 404);
    return fromBackend(
      await requestContext(request)
        .api()
        .DELETE('/api/v1/messages/{id}', { params: { path: { id: id.data } } }),
      (message) => okResponse(message),
    );
  },
);
