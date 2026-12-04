/**
 * Erreurs de l'API (Problem Details, RFC 9457) réduites à ce dont l'interface a besoin : un code
 * métier stable à traduire et quelques détails (essais restants, délai). Aucun message brut du
 * serveur n'est jamais affiché.
 */
export type Problem = {
  /** Code métier du backend (`OTP_EXPIRED`…) ou code client (`NETWORK`, `OFFLINE`, `UNKNOWN`). */
  code: string;
  status?: number;
  remainingAttempts?: number;
  retryAfterSeconds?: number;
  /** Motif de `PASSWORD_TOO_WEAK` : TOO_SHORT, TOO_LONG, TOO_COMMON, CONTAINS_PHONE_NUMBER. */
  reason?: string;
};

/** Codes produits côté client (pas par le backend). */
export const CLIENT_ERROR_CODES = ['NETWORK', 'OFFLINE', 'SESSION_EXPIRED', 'UNKNOWN'] as const;

/** Codes que les écrans doivent savoir expliquer (chacun a une traduction, mobile et web). */
export const KNOWN_ERROR_CODES = [
  // identity
  'OTP_INVALID',
  'OTP_EXPIRED',
  'OTP_TOO_MANY_ATTEMPTS',
  'OTP_RESEND_TOO_EARLY',
  'SMS_DELIVERY_FAILED',
  'PASSWORD_TOO_WEAK',
  'PASSWORD_TOO_WEAK_TOO_SHORT',
  'PASSWORD_TOO_WEAK_TOO_LONG',
  'PASSWORD_TOO_WEAK_TOO_COMMON',
  'PASSWORD_TOO_WEAK_CONTAINS_PHONE_NUMBER',
  'ROLE_NOT_SELF_ASSIGNABLE',
  'PHONE_ALREADY_REGISTERED',
  'INVALID_CREDENTIALS',
  'ACCOUNT_SUSPENDED',
  'INVALID_REFRESH_TOKEN',
  'REFRESH_TOKEN_REUSED',
  'CURRENT_PASSWORD_INVALID',
  'SESSION_NOT_FOUND',
  'USER_NOT_FOUND',
  // storage (photos)
  'MEDIA_NOT_FOUND',
  'MEDIA_TYPE_NOT_ALLOWED',
  'MEDIA_TOO_LARGE',
  'MEDIA_INVALID_IMAGE',
  'MEDIA_NOT_UPLOADED',
  'MEDIA_NOT_READY',
  // marketplace (annonces)
  'LISTING_NOT_FOUND',
  'LISTING_NOT_OWNED',
  'LISTING_ALREADY_EXISTS',
  'LISTING_STATUS_CONFLICT',
  'LISTING_EXPIRED',
  'LISTING_PRODUCT_INVALID',
  'LISTING_UNIT_INVALID',
  'LISTING_REGION_INVALID',
  'LISTING_AVAILABILITY_INVALID',
  'LISTING_PHOTOS_INVALID',
  'LISTING_PHOTO_IN_USE',
  // marketplace (demandes d'achat)
  'PURCHASE_REQUEST_NOT_FOUND',
  'PURCHASE_REQUEST_NOT_ALLOWED',
  'PURCHASE_REQUEST_ALREADY_EXISTS',
  'PURCHASE_REQUEST_STATUS_CONFLICT',
  'PURCHASE_REQUEST_ALREADY_PENDING',
  'PURCHASE_REQUEST_OWN_LISTING',
  'PURCHASE_REQUEST_INVALID',
  'LISTING_UNAVAILABLE',
  'STOCK_INSUFFICIENT',
  // trade (négociations, commandes)
  'NEGOTIATION_NOT_FOUND',
  'NEGOTIATION_ALREADY_EXISTS',
  'NEGOTIATION_SOURCE_INVALID',
  'NEGOTIATION_STATUS_CONFLICT',
  'NEGOTIATION_NOT_YOUR_TURN',
  'NEGOTIATION_OFFER_OUTDATED',
  'OFFER_INVALID',
  'ORDER_NOT_FOUND',
  'ORDER_NOT_ALLOWED',
  'ORDER_STATUS_CONFLICT',
  // messaging
  'CONVERSATION_NOT_FOUND',
  'CONVERSATION_SOURCE_INVALID',
  'MESSAGE_NOT_FOUND',
  'MESSAGE_NOT_ALLOWED',
  'IDEMPOTENCY_KEY_REUSED',
  'IDEMPOTENCY_REQUEST_IN_PROGRESS',
  // moderation (confiance)
  'VERIFICATION_NOT_FOUND',
  'VERIFICATION_ALREADY_PENDING',
  'VERIFICATION_ALREADY_VERIFIED',
  'VERIFICATION_CONSENT_REQUIRED',
  'VERIFICATION_ALREADY_DECIDED',
  'REPORT_NOT_FOUND',
  'REPORT_ALREADY_EXISTS',
  'REPORT_TARGET_INVALID',
  'REPORT_ALREADY_RESOLVED',
  'REPORT_ACTION_INVALID',
  'RATING_NOT_ALLOWED',
  'RATING_ALREADY_EXISTS',
  'DISPUTE_NOT_FOUND',
  'DISPUTE_NOT_ALLOWED',
  'DISPUTE_ALREADY_OPEN',
  'DISPUTE_ALREADY_CLOSED',
  // common
  'CONFLICT',
  'VALIDATION_FAILED',
  'MALFORMED_REQUEST',
  'UNAUTHENTICATED',
  'ACCESS_DENIED',
  'NOT_FOUND',
  'TOO_MANY_REQUESTS',
  'INTERNAL_ERROR',
  // BFF web
  'ORIGIN_REJECTED',
  // client
  ...CLIENT_ERROR_CODES,
] as const;

const PASSWORD_REASONS = ['TOO_SHORT', 'TOO_LONG', 'TOO_COMMON', 'CONTAINS_PHONE_NUMBER'];

function numberOrUndefined(value: unknown): number | undefined {
  return typeof value === 'number' && Number.isFinite(value) ? value : undefined;
}

/** Réponse HTTP en erreur → `Problem`. Corps absent ou non conforme → repli selon le statut. */
export function toProblem(status: number, body: unknown): Problem {
  const raw = (body && typeof body === 'object' ? body : {}) as Record<string, unknown>;
  const code =
    typeof raw.code === 'string' && /^[A-Z][A-Z0-9_]*$/.test(raw.code)
      ? raw.code
      : status >= 500
        ? 'INTERNAL_ERROR'
        : status === 401
          ? 'UNAUTHENTICATED'
          : status === 429
            ? 'TOO_MANY_REQUESTS'
            : 'UNKNOWN';
  const problem: Problem = { code, status };
  const remainingAttempts = numberOrUndefined(raw.remainingAttempts);
  const retryAfterSeconds = numberOrUndefined(raw.retryAfterSeconds);
  if (remainingAttempts !== undefined) problem.remainingAttempts = remainingAttempts;
  if (retryAfterSeconds !== undefined) problem.retryAfterSeconds = retryAfterSeconds;
  if (typeof raw.reason === 'string') problem.reason = raw.reason;
  return problem;
}

/** Problème réseau (pas de réponse du serveur, délai dépassé). */
export const NETWORK_PROBLEM: Problem = Object.freeze({ code: 'NETWORK' });

/** Garde de type pour un `Problem` transporté (ex. corps JSON du BFF web). */
export function isProblem(value: unknown): value is Problem {
  return (
    typeof value === 'object' &&
    value !== null &&
    'code' in value &&
    typeof (value as { code: unknown }).code === 'string'
  );
}

/**
 * Clé de traduction du message (namespace `errors` / `Errors`). Le motif d'un mot de passe refusé
 * donne un message précis ; un code inconnu donne le message générique `UNKNOWN`.
 */
export function errorMessageKey(problem: Problem): string {
  if (
    problem.code === 'PASSWORD_TOO_WEAK' &&
    problem.reason &&
    PASSWORD_REASONS.includes(problem.reason)
  ) {
    return `PASSWORD_TOO_WEAK_${problem.reason}`;
  }
  return (KNOWN_ERROR_CODES as readonly string[]).includes(problem.code) ? problem.code : 'UNKNOWN';
}
