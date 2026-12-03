import { profileSchema } from '@agriconnect/shared';
import { fromBackend, mutation, okResponse, requestContext } from '@/lib/bff';

export const PATCH = mutation(profileSchema, async (request, body) =>
  fromBackend(await requestContext(request).api().PATCH('/api/v1/me', { body }), (me) =>
    okResponse(me),
  ),
);
