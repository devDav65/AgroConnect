import { createApiClient } from '@agriconnect/api-client';

/** URL du backend, lue côté serveur uniquement (jamais exposée au navigateur). */
export function backendUrl(): string {
  return process.env.BACKEND_URL ?? 'http://localhost:8080';
}

/**
 * Client typé du backend. `accessToken` facultatif (connexion, inscription). L'IP et le
 * User-Agent du navigateur sont transmis (limites de débit, sessions, audit).
 */
export function backendClient(
  options: { accessToken?: string; forwardedFor?: string; userAgent?: string } = {},
) {
  const headers: Record<string, string> = {};
  if (options.accessToken) headers.Authorization = `Bearer ${options.accessToken}`;
  if (options.forwardedFor) headers['X-Forwarded-For'] = options.forwardedFor;
  if (options.userAgent) headers['User-Agent'] = options.userAgent.slice(0, 255);
  return createApiClient(backendUrl(), { headers, cache: 'no-store' });
}
