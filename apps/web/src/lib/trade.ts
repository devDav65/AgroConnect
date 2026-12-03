import 'server-only';
import type { components } from '@agriconnect/api-client';
import type { TradeRole } from '@agriconnect/shared';
import { cache } from 'react';
import { load } from './account';

export type Negotiation = components['schemas']['NegotiationResponse'];
export type NegotiationStatus = NonNullable<Negotiation['status']>;
export type Offer = components['schemas']['OfferDto'];
export type Order = components['schemas']['OrderResponse'];

export const NEGOTIATION_STATUSES: NegotiationStatus[] = ['OPEN', 'AGREED', 'BROKEN', 'EXPIRED'];

/** Mes négociations (les 100 plus récemment actives), par statut ou pour une demande. */
export const getMyNegotiations = cache(
  (status: NegotiationStatus | null, purchaseRequestId: string | null) =>
    load((api) =>
      api.GET('/api/v1/me/negotiations', {
        params: {
          query: {
            page: 0,
            size: 100,
            sort: 'updatedAt,desc',
            ...(status ? { status } : {}),
            ...(purchaseRequestId ? { purchaseRequestId } : {}),
          },
        },
      }),
    ),
);

export const getNegotiation = cache((id: string) =>
  load((api) => api.GET('/api/v1/negotiations/{id}', { params: { path: { id } } })),
);

/** Mes commandes comme acheteur (achats) ou vendeur (ventes). */
export const getMyOrders = cache((side: TradeRole) =>
  load((api) =>
    api.GET('/api/v1/me/orders', {
      params: { query: { page: 0, size: 100, sort: 'createdAt,desc', side } },
    }),
  ),
);

export const getOrder = cache((id: string) =>
  load((api) => api.GET('/api/v1/orders/{id}', { params: { path: { id } } })),
);

/** Mes annonces (pour proposer un produit sur un besoin). */
export const getMyListings = cache(() =>
  load((api) =>
    api.GET('/api/v1/me/listings', {
      params: { query: { page: 0, size: 100, sort: 'updatedAt,desc' } },
    }),
  ),
);

/** Statut de négociation lu dans l'URL ; inconnu → aucun filtre. */
export function parseNegotiationStatus(value: unknown): NegotiationStatus | null {
  return NEGOTIATION_STATUSES.find((status) => status === value) ?? null;
}
