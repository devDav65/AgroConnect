import 'server-only';
import type { components } from '@agriconnect/api-client';
import { toProblem } from '@agriconnect/shared';
import { headers } from 'next/headers';
import { cache } from 'react';
import { load, type Loaded } from './account';
import { backendClient } from './backend';

/** Confiance (ADR 0012) : vérification, évaluations, litiges. */
export type Party = components['schemas']['PartyDto'];
export type RatingSummary = components['schemas']['RatingSummary'];
export type MyVerification = components['schemas']['VerificationResponse'];
export type OrderRatings = components['schemas']['OrderRatings'];
export type Dispute = components['schemas']['DisputeView'];

/** Résumé public des évaluations d'un utilisateur (sans compte) ; l'IP du visiteur est transmise. */
export const getRatingSummary = cache(async (userId: string): Promise<Loaded<RatingSummary>> => {
  const h = await headers();
  const forwardedFor = h.get('x-forwarded-for')?.split(',')[0]?.trim();
  try {
    const { data, error, response } = await backendClient(forwardedFor ? { forwardedFor } : {}).GET(
      '/api/v1/users/{userId}/ratings',
      {
        params: { path: { userId }, query: { page: 0, size: 1 } },
      },
    );
    if (!response.ok || data === undefined) {
      return { ok: false, problem: toProblem(response.status, error) };
    }
    return { ok: true, data };
  } catch {
    return { ok: false, problem: { code: 'NETWORK' } };
  }
});

export const getMyVerification = cache(() => load((api) => api.GET('/api/v1/me/verification')));

export const getOrderRatings = cache((orderId: string) =>
  load((api) => api.GET('/api/v1/orders/{orderId}/ratings', { params: { path: { orderId } } })),
);

export const getMyDisputes = cache(() =>
  load((api) => api.GET('/api/v1/me/disputes', { params: { query: { page: 0, size: 100 } } })),
);

export const getDispute = cache((id: string) =>
  load((api) => api.GET('/api/v1/disputes/{id}', { params: { path: { id } } })),
);

/** Moyenne arrondie à une décimale, avec une virgule (« 4,5 »). */
export function formatAverage(average: number | undefined): string {
  return (Math.round((average ?? 0) * 10) / 10).toFixed(1).replace('.', ',');
}
