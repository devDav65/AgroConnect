import { z } from 'zod';
import { fromBackend, mutation, okResponse, problemResponse, requestContext } from '@/lib/bff';
import { version } from '../../offer-fields';

export const POST = mutation(
  z.object({ version }),
  async (request, body, context: RouteContext<'/api/me/negotiations/[id]/break'>) => {
    const id = z.uuid().safeParse((await context.params).id);
    if (!id.success) return problemResponse({ code: 'NEGOTIATION_NOT_FOUND' }, 404);
    return fromBackend(
      await requestContext(request)
        .api()
        .POST('/api/v1/negotiations/{id}/break', {
          params: { path: { id: id.data } },
          body: { version: body.version },
        }),
      (updated) => okResponse(updated),
    );
  },
);
