import type { components } from '@agriconnect/api-client';
import { useInfiniteQuery, useQuery } from '@tanstack/react-query';
import { api } from '@/api/client';
import { unwrap } from '@/lib/account';
import { toSearchQuery, type SearchFilters } from '@/lib/search-filters';

export type Listing = components['schemas']['ListingResponse'];
export type ListingStatus = NonNullable<Listing['status']>;

const PAGE_SIZE = 20;

export const listingQueryKey = (id: string) => ['listings', 'detail', id] as const;

/** Recherche paginée (défilement infini). Gardée en cache : consultable hors ligne. */
export function useListingSearch(filters: SearchFilters) {
  return useInfiniteQuery({
    queryKey: ['listings', 'search', filters],
    initialPageParam: 0,
    queryFn: ({ pageParam }) =>
      unwrap(() =>
        api.GET('/api/v1/listings', {
          params: { query: toSearchQuery(filters, pageParam, PAGE_SIZE) },
        }),
      ),
    getNextPageParam: (last) =>
      last.page !== undefined && last.totalPages !== undefined && last.page + 1 < last.totalPages
        ? last.page + 1
        : undefined,
  });
}

export function useListing(id: string) {
  return useQuery({
    queryKey: listingQueryKey(id),
    queryFn: () => unwrap(() => api.GET('/api/v1/listings/{id}', { params: { path: { id } } })),
    enabled: id !== '',
  });
}

export const myListingsQueryKey = ['my-listings'] as const;

/** Mes annonces publiées, en pause, closes ou expirées (les 100 plus récentes). */
export function useMyListings() {
  return useQuery({
    queryKey: [...myListingsQueryKey, 'all'],
    queryFn: () =>
      unwrap(() =>
        api.GET('/api/v1/me/listings', {
          params: { query: { page: 0, size: 100, sort: 'updatedAt,desc' } },
        }),
      ),
  });
}
