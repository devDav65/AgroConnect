import 'server-only';
import type { components } from '@agriconnect/api-client';
import { cache } from 'react';
import { load } from './account';

export type PurchaseRequest = components['schemas']['PurchaseRequestResponse'];
export type PurchaseRequestAction = 'accept' | 'decline' | 'cancel';

const LIST = { page: 0, size: 100, sort: 'createdAt,desc' };

/** Mes demandes envoyées et mes besoins (les 100 plus récents). */
export const getSentRequests = cache(() =>
  load((api) => api.GET('/api/v1/me/purchase-requests', { params: { query: LIST } })),
);

/** Demandes reçues sur mes annonces (producteur). */
export const getReceivedRequests = cache(() =>
  load((api) => api.GET('/api/v1/me/purchase-requests/received', { params: { query: LIST } })),
);

/** Besoins ouverts des acheteurs (producteur), filtrés par région. */
export const getOpenNeeds = cache((regionCode: string | null) =>
  load((api) =>
    api.GET('/api/v1/purchase-requests', {
      params: { query: { page: 0, size: 50, ...(regionCode ? { regionCode } : {}) } },
    }),
  ),
);

export const getPurchaseRequest = cache((id: string) =>
  load((api) => api.GET('/api/v1/purchase-requests/{id}', { params: { path: { id } } })),
);

/** Actions possibles pour le lecteur, d'après sa place et le statut. */
export function availableActions(request: PurchaseRequest): PurchaseRequestAction[] {
  if (request.viewerRole === 'SELLER' && request.status === 'PENDING') return ['accept', 'decline'];
  if (
    request.viewerRole === 'BUYER' &&
    (request.status === 'PENDING' || request.status === 'OPEN')
  ) {
    return ['cancel'];
  }
  return [];
}
