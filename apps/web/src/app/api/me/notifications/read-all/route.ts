import { fromBackend, mutation, okResponse, requestContext } from '@/lib/bff';

export const POST = mutation(null, async (request) =>
  fromBackend(
    await requestContext(request).api().POST('/api/v1/me/notifications/read-all'),
    (result) => okResponse(result),
  ),
);
