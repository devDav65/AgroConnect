import { changePasswordSchema } from '@agriconnect/shared';
import { fromBackend, mutation, okResponse, requestContext } from '@/lib/bff';

export const PUT = mutation(changePasswordSchema, async (request, body) =>
  fromBackend(
    await requestContext(request)
      .api()
      .PUT('/api/v1/me/password', {
        body: { currentPassword: body.currentPassword, newPassword: body.password },
      }),
    () => okResponse(null),
  ),
);
