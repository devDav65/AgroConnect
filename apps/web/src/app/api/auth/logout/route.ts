import { mutation, okResponse, requestContext } from '@/lib/bff';
import { ACCESS_COOKIE, REFRESH_COOKIE } from '@/lib/session-cookies';

/** Révocation côté serveur si possible, puis cookies effacés dans tous les cas. */
export const POST = mutation(null, async (request) => {
  const context = requestContext(request);
  if (context.accessToken) {
    await context
      .api()
      .POST('/api/v1/auth/logout')
      .catch(() => undefined);
  }
  const response = okResponse(null);
  response.cookies.delete(ACCESS_COOKIE);
  response.cookies.delete(REFRESH_COOKIE);
  return response;
});
