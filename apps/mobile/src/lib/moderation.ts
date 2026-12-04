import type { components } from '@agriconnect/api-client';
import { reportRequestBody, type ReportReason, type ReportTargetType } from '@agriconnect/shared';
import { useQuery } from '@tanstack/react-query';
import { api, call } from '@/api/client';
import { unwrap } from '@/lib/account';

/**
 * Confiance (ADR 0012) : signalements, résumé des évaluations. Rien de tout cela n'est persisté
 * sur le téléphone (racine `moderation` absente de la liste des requêtes persistées).
 */

export type Party = components['schemas']['PartyDto'];
export type RatingSummary = components['schemas']['RatingSummary'];

export const moderationKey = ['moderation'] as const;

/** Note moyenne et nombre d'évaluations publiées d'un utilisateur (endpoint public). */
export function useRatingSummary(userId: string | undefined) {
  return useQuery({
    enabled: !!userId,
    queryKey: [...moderationKey, 'ratings', userId],
    queryFn: () =>
      unwrap(() =>
        api.GET('/api/v1/users/{userId}/ratings', {
          params: { path: { userId: userId ?? '' }, query: { page: 0, size: 1 } },
        }),
      ),
    staleTime: 5 * 60_000,
  });
}

/** `POST /reports` : jamais mis en file d'attente, l'écran exige le réseau. */
export function sendReport(
  targetType: ReportTargetType,
  targetId: string,
  values: { reason: ReportReason; comment: string },
) {
  return call(() =>
    api.POST('/api/v1/reports', { body: reportRequestBody(targetType, targetId, values) }),
  );
}

/** Moyenne arrondie à une décimale, avec une virgule (« 4,5 »). */
export function formatAverage(average: number | undefined): string {
  return (Math.round((average ?? 0) * 10) / 10).toFixed(1).replace('.', ',');
}

export type MyVerification = components['schemas']['VerificationResponse'];
export const verificationQueryKey = [...moderationKey, 'verification'] as const;

/** Statut de vérification du compte et dernière demande (jamais persisté sur le téléphone). */
export function useMyVerification() {
  return useQuery({
    queryKey: verificationQueryKey,
    queryFn: () => unwrap(() => api.GET('/api/v1/me/verification')),
    staleTime: 0,
  });
}
