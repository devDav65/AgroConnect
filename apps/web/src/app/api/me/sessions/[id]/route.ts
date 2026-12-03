import { z } from 'zod';
import { fromBackend, mutation, okResponse, problemResponse, requestContext } from '@/lib/bff';

const sessionId = z.uuid();

export const DELETE = mutation(
  null,
  async (request, _body, { params }: RouteContext<'/api/me/sessions/[id]'>) => {
    const parsed = sessionId.safeParse((await params).id);
    // Identifiant invalide : même réponse qu'une session inconnue (pas d'énumération).
    if (!parsed.success) return problemResponse({ code: 'SESSION_NOT_FOUND' }, 404);
    return fromBackend(
      await requestContext(request)
        .api()
        .DELETE('/api/v1/me/sessions/{sessionId}', {
          params: { path: { sessionId: parsed.data } },
        }),
      () => okResponse(null),
    );
  },
);
