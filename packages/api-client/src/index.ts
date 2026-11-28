import createClient, { type ClientOptions } from 'openapi-fetch';
import type { components, paths } from './schema';

export type { components, paths };

/**
 * Crée un client typé à partir du contrat OpenAPI. `baseUrl` : URL du backend
 * (ex. http://localhost:8080). Les types viennent de `src/schema.d.ts`, régénéré par
 * `make gen-api` après chaque changement d'API.
 */
export function createApiClient(baseUrl: string, options: Omit<ClientOptions, 'baseUrl'> = {}) {
  return createClient<paths>({ ...options, baseUrl });
}

export type ApiClient = ReturnType<typeof createApiClient>;
