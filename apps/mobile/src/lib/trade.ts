import type { components } from '@agriconnect/api-client';
import {
  offerSchema,
  type OfferInput,
  type OrderAction,
  type OrderStatus,
  type PaymentStatus,
  type TradeRole,
} from '@agriconnect/shared';
import { useQuery } from '@tanstack/react-query';
import { api } from '@/api/client';
import { unwrap } from '@/lib/account';

export type Negotiation = components['schemas']['NegotiationResponse'];
export type NegotiationStatus = NonNullable<Negotiation['status']>;
export type Offer = components['schemas']['OfferDto'];
export type OfferFields = components['schemas']['OfferFields'];
export type Order = components['schemas']['OrderResponse'];

/** Négociations et commandes : invalidées ensemble après une action. */
export const tradeKey = ['trade'] as const;
export const negotiationQueryKey = (id: string) => [...tradeKey, 'negotiation', id] as const;
export const orderQueryKey = (id: string) => [...tradeKey, 'order', id] as const;

const LIST = { page: 0, size: 100, sort: 'updatedAt,desc' };

/** Mes négociations (les 100 plus récemment actives), par statut ou pour une demande. */
export function useMyNegotiations(
  filter: { status?: NegotiationStatus; purchaseRequestId?: string },
  enabled = true,
) {
  return useQuery({
    enabled,
    queryKey: [
      ...tradeKey,
      'negotiations',
      filter.status ?? null,
      filter.purchaseRequestId ?? null,
    ],
    queryFn: () =>
      unwrap(() =>
        api.GET('/api/v1/me/negotiations', { params: { query: { ...LIST, ...filter } } }),
      ),
  });
}

export function useNegotiation(id: string) {
  return useQuery({
    queryKey: negotiationQueryKey(id),
    queryFn: () => unwrap(() => api.GET('/api/v1/negotiations/{id}', { params: { path: { id } } })),
  });
}

/** Mes commandes comme acheteur (achats) ou vendeur (ventes). */
export function useMyOrders(side: TradeRole) {
  return useQuery({
    queryKey: [...tradeKey, 'orders', side],
    queryFn: () =>
      unwrap(() =>
        api.GET('/api/v1/me/orders', {
          params: { query: { page: 0, size: 100, sort: 'createdAt,desc', side } },
        }),
      ),
  });
}

export function useOrder(id: string) {
  return useQuery({
    queryKey: orderQueryKey(id),
    queryFn: () => unwrap(() => api.GET('/api/v1/orders/{id}', { params: { path: { id } } })),
  });
}

/** Offre saisie → corps de l'API (champs facultatifs omis). */
export function toOfferFields(input: OfferInput, today?: string): OfferFields {
  const values = offerSchema(today).parse(input);
  return {
    quantity: values.quantity,
    unitPriceXof: values.unitPriceXof,
    ...(values.deliveryDate ? { deliveryDate: values.deliveryDate } : {}),
    ...(values.note ? { note: values.note } : {}),
  };
}

/** Offre de l'API → valeurs du formulaire (contre-offre préremplie). */
export function toOfferInput(offer: Offer | undefined): OfferInput {
  return {
    quantity: offer?.quantity ? String(Number(offer.quantity)) : '',
    unitPriceXof: offer?.unitPriceXof != null ? String(offer.unitPriceXof) : '',
    deliveryDate: offer?.deliveryDate ?? null,
    note: '',
  };
}

/** Action sur une commande ; appels typés (pas de chemin construit). */
export function orderAction(id: string, action: OrderAction, version: number, reason = '') {
  const params = { params: { path: { id } } };
  const body = { version };
  switch (action) {
    case 'deliver':
      return api.POST('/api/v1/orders/{id}/deliver', { ...params, body });
    case 'receive':
      return api.POST('/api/v1/orders/{id}/receive', { ...params, body });
    case 'declarePayment':
      return api.POST('/api/v1/orders/{id}/declare-payment', { ...params, body });
    case 'confirmPayment':
      return api.POST('/api/v1/orders/{id}/confirm-payment', { ...params, body });
    case 'cancel':
      return api.POST('/api/v1/orders/{id}/cancel', { ...params, body: { ...body, reason } });
  }
}

/** Statuts typés de l'API (champs facultatifs dans le client généré). */
export function orderState(order: Order): { status: OrderStatus; paymentStatus: PaymentStatus } {
  return { status: order.status ?? 'CONFIRMED', paymentStatus: order.paymentStatus ?? 'NONE' };
}
