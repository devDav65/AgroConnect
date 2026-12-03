import type { components } from '@agriconnect/api-client';
import { useQuery } from '@tanstack/react-query';
import { api } from '@/api/client';
import { unwrap } from '@/lib/account';

export type Catalog = components['schemas']['PublicCatalog'];

export const catalogQueryKey = ['catalog'] as const;

/**
 * Référentiels (catégories, produits, unités, régions). Change rarement : rafraîchi au plus
 * une fois par heure, et toujours disponible hors ligne grâce au cache persisté.
 */
export function useCatalog() {
  return useQuery({
    queryKey: catalogQueryKey,
    queryFn: () => unwrap(() => api.GET('/api/v1/catalog')),
    staleTime: 60 * 60 * 1000,
  });
}

export { catalogLabels, localized, type CatalogLabels } from '@/lib/catalog-labels';
