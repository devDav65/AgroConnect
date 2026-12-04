import { PERMISSIONS } from './permissions';

/** Valeurs des filtres et des statuts de modération (ADR 0012), mêmes codes que l'API. */
export const VERIFICATION_STATUSES_REVIEW = ['PENDING', 'APPROVED', 'REJECTED'] as const;
export const REPORT_STATUSES = ['OPEN', 'DISMISSED', 'ACTIONED'] as const;
export const REPORT_TARGET_TYPES = ['LISTING', 'PURCHASE_REQUEST', 'MESSAGE', 'USER'] as const;
export const DISPUTE_STATUSES = ['OPEN', 'RESOLVED', 'REJECTED'] as const;

export type ReportAction = 'dismissal' | 'listing-removal' | 'message-hiding' | 'user-suspension';
export const REPORT_ACTIONS: readonly ReportAction[] = [
  'dismissal',
  'listing-removal',
  'message-hiding',
  'user-suspension',
];

/**
 * Mesures proposées pour un signalement : seulement s'il est ouvert et avec `report:review` ;
 * retrait pour une annonce, masquage pour un message, suspension avec `user:suspend` en plus.
 * Le backend refait tous ces contrôles.
 */
export function reportActionsFor(
  report: { status?: string; targetType?: string },
  permissions: readonly string[],
): ReportAction[] {
  if (report.status !== 'OPEN' || !permissions.includes(PERMISSIONS.reportReview)) return [];
  const actions: ReportAction[] = ['dismissal'];
  if (report.targetType === 'LISTING') actions.push('listing-removal');
  if (report.targetType === 'MESSAGE') actions.push('message-hiding');
  if (permissions.includes(PERMISSIONS.userSuspend)) actions.push('user-suspension');
  return actions;
}

/** Tonalité d'un badge de statut de modération. */
export function moderationTone(
  status: string | undefined,
): 'success' | 'warning' | 'danger' | 'neutral' {
  switch (status) {
    case 'PENDING':
    case 'OPEN':
      return 'warning';
    case 'APPROVED':
    case 'RESOLVED':
      return 'success';
    case 'REJECTED':
    case 'ACTIONED':
      return 'danger';
    default:
      return 'neutral';
  }
}

/** Durée de validité des URL signées des pièces d'identité (backend : 5 minutes). */
export const DOCUMENT_URL_TTL_MS = 5 * 60 * 1000;

/**
 * Origine du stockage S3 autorisée dans la CSP (`img-src`) pour afficher les pièces d'identité
 * par URL signée : `S3_PUBLIC_ENDPOINT`, sinon `S3_ENDPOINT` (comme le backend). URL invalide ou
 * protocole autre que http(s) → aucune origine ajoutée.
 */
export function storageOrigin(env: {
  S3_PUBLIC_ENDPOINT?: string;
  S3_ENDPOINT?: string;
}): string | null {
  const raw = env.S3_PUBLIC_ENDPOINT?.trim() || env.S3_ENDPOINT?.trim();
  if (!raw) return null;
  try {
    const url = new URL(raw);
    return url.protocol === 'http:' || url.protocol === 'https:' ? url.origin : null;
  } catch {
    return null;
  }
}
