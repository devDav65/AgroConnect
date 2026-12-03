import type { components } from '@agriconnect/api-client';
import { useQuery } from '@tanstack/react-query';
import { api } from '@/api/client';
import { unwrap } from '@/lib/account';

export type PurchaseRequest = components['schemas']['PurchaseRequestResponse'];
export type PurchaseRequestStatus = NonNullable<PurchaseRequest['status']>;
export type PurchaseRequestAction = 'accept' | 'decline' | 'cancel';

/** Toutes les listes et fiches de demandes : invalidées ensemble après une action. */
export const purchaseRequestsKey = ['purchase-requests'] as const;
export const purchaseRequestQueryKey = (id: string) =>
  [...purchaseRequestsKey, 'detail', id] as const;

const LIST = { page: 0, size: 100, sort: 'createdAt,desc' };

/** Mes demandes envoyées et mes besoins (les 100 plus récents). */
export function useSentRequests() {
  return useQuery({
    queryKey: [...purchaseRequestsKey, 'sent'],
    queryFn: () =>
      unwrap(() => api.GET('/api/v1/me/purchase-requests', { params: { query: LIST } })),
  });
}

/** Demandes reçues sur mes annonces (producteur). */
export function useReceivedRequests() {
  return useQuery({
    queryKey: [...purchaseRequestsKey, 'received'],
    queryFn: () =>
      unwrap(() => api.GET('/api/v1/me/purchase-requests/received', { params: { query: LIST } })),
  });
}

/** Besoins ouverts des acheteurs (producteur), filtrés par région. */
export function useOpenNeeds(regionCode: string | null) {
  return useQuery({
    queryKey: [...purchaseRequestsKey, 'needs', regionCode],
    queryFn: () =>
      unwrap(() =>
        api.GET('/api/v1/purchase-requests', {
          params: { query: { page: 0, size: 50, ...(regionCode ? { regionCode } : {}) } },
        }),
      ),
  });
}

export function usePurchaseRequest(id: string) {
  return useQuery({
    queryKey: purchaseRequestQueryKey(id),
    queryFn: () =>
      unwrap(() => api.GET('/api/v1/purchase-requests/{id}', { params: { path: { id } } })),
  });
}

/** Action sur une demande ; appels typés (pas de chemin construit). */
export function respond(id: string, action: PurchaseRequestAction) {
  const params = { params: { path: { id } } };
  switch (action) {
    case 'accept':
      return api.POST('/api/v1/purchase-requests/{id}/accept', params);
    case 'decline':
      return api.POST('/api/v1/purchase-requests/{id}/decline', params);
    case 'cancel':
      return api.POST('/api/v1/purchase-requests/{id}/cancel', params);
  }
}

/** Actions possibles pour le lecteur, d'après sa place et le statut. */
export function availableActions(request: PurchaseRequest): PurchaseRequestAction[] {
  if (request.viewerRole === 'SELLER' && request.status === 'PENDING') return ['accept', 'decline'];
  if (request.viewerRole === 'BUYER' && (request.status === 'PENDING' || request.status === 'OPEN'))
    return ['cancel'];
  return [];
}
