import { passwordResetRequestSchema } from '@agriconnect/shared';
import { fromBackend, mutation, okResponse, requestContext } from '@/lib/bff';

export const POST = mutation(passwordResetRequestSchema, async (request, body) => {
  const api = requestContext(request).api(false);
  return fromBackend(await api.POST('/api/v1/auth/password-reset', { body }), () =>
    okResponse(null),
  );
});
