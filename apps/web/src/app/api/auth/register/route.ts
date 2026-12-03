import { registerRequestSchema } from '@agriconnect/shared';
import { browserDeviceId, fromBackend, mutation, requestContext } from '@/lib/bff';
import { sessionResponse } from '@/lib/open-session';

export const POST = mutation(registerRequestSchema, async (request, body) => {
  const device = browserDeviceId(request);
  const api = requestContext(request).api(false);
  return fromBackend(
    await api.POST('/api/v1/auth/register', { body: { ...body, deviceId: device.deviceId } }),
    (tokens) => sessionResponse(tokens, device),
  );
});
