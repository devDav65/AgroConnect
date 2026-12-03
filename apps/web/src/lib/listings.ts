import 'server-only';
import { createApiClient, type components } from '@agriconnect/api-client';
import { toProblem, type Problem } from '@agriconnect/shared';
import { headers } from 'next/headers';
import { backendClient, backendUrl } from './backend';
import { toApiQuery, type WebSearchFilters } from './listing-search';

export type Listing = components['schemas']['ListingResponse'];
export type Catalog = components['schemas']['PublicCatalog'];
type Page = components['schemas']['PageResponseListingResponse'];

type Loaded<T> = { ok: true; data: T } | { ok: false; problem: Problem };

/** Catalogue public : change rarement, gardé 5 minutes en cache côté serveur. */
const catalogClient = () =>
  createApiClient(backendUrl(), { cache: 'force-cache', next: { revalidate: 300 } });

export async function getCatalog(): Promise<Catalog | undefined> {
  try {
    const { data } = await catalogClient().GET('/api/v1/catalog');
    return data;
  } catch {
    return undefined;
  }
}

/** Recherche et fiche publiques : anonymes, l'IP du visiteur est transmise (limites de débit). */
async function publicApi() {
  const h = await headers();
  const forwardedFor = h.get('x-forwarded-for')?.split(',')[0]?.trim();
  return backendClient(forwardedFor ? { forwardedFor } : {});
}

async function load<T>(
  request: () => Promise<{ data?: T; error?: unknown; response: Response }>,
): Promise<Loaded<T>> {
  try {
    const { data, error, response } = await request();
    if (!response.ok || data === undefined) {
      return { ok: false, problem: toProblem(response.status, error) };
    }
    return { ok: true, data };
  } catch {
    return { ok: false, problem: { code: 'NETWORK' } };
  }
}

export async function searchListings(filters: WebSearchFilters): Promise<Loaded<Page>> {
  const api = await publicApi();
  return load(() => api.GET('/api/v1/listings', { params: { query: toApiQuery(filters) } }));
}

export async function getListing(id: string): Promise<Loaded<Listing>> {
  const api = await publicApi();
  return load(() => api.GET('/api/v1/listings/{id}', { params: { path: { id } } }));
}
