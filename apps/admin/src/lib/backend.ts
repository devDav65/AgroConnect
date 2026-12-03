import 'server-only';
import { createApiClient } from '@agriconnect/api-client';

/** URL du backend, lue côté serveur uniquement (jamais exposée au navigateur). */
export function backendUrl(): string {
  return process.env.BACKEND_URL ?? 'http://localhost:8080';
}

/** Client typé du backend ; `accessToken` facultatif (étapes de connexion). */
export function backendClient(accessToken?: string, forwardedFor?: string) {
  const headers: Record<string, string> = {};
  if (accessToken) headers.Authorization = `Bearer ${accessToken}`;
  if (forwardedFor) headers['X-Forwarded-For'] = forwardedFor;
  return createApiClient(backendUrl(), { headers, cache: 'no-store' });
}
