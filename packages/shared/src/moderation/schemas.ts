import { z } from 'zod';

/**
 * Confiance (ADR 0012), mobile et web : signalements, évaluations, litiges, vérification
 * d'identité. Messages de validation : clés de traduction (namespace `forms` / `Forms`). Le
 * backend reste seul juge (droits, délais, doublons).
 */

export const REPORT_REASONS = [
  'FRAUD',
  'PROHIBITED',
  'WRONG_INFO',
  'SPAM',
  'ABUSE',
  'OTHER',
] as const;
export type ReportReason = (typeof REPORT_REASONS)[number];

/** Contenus signalables depuis les écrans (le besoin ouvert n'est pas proposé au lot 10c). */
export type ReportTargetType = 'LISTING' | 'MESSAGE' | 'USER';

export const REPORT_COMMENT_MAX_LENGTH = 500;
export const RATING_COMMENT_MAX_LENGTH = 300;
export const DISPUTE_DESCRIPTION_MIN_LENGTH = 10;
export const DISPUTE_DESCRIPTION_MAX_LENGTH = 1000;

export const reportSchema = z.object({
  reason: z.enum(REPORT_REASONS, { error: 'reasonRequired' }),
  comment: z.string().trim().max(REPORT_COMMENT_MAX_LENGTH, 'tooLong'),
});

export const ratingSchema = z.object({
  stars: z
    .number({ error: 'starsRequired' })
    .int('starsRequired')
    .min(1, 'starsRequired')
    .max(5, 'starsRequired'),
  comment: z.string().trim().max(RATING_COMMENT_MAX_LENGTH, 'tooLong'),
});

export const disputeSchema = z.object({
  description: z
    .string()
    .trim()
    .min(1, 'required')
    .min(DISPUTE_DESCRIPTION_MIN_LENGTH, 'disputeTooShort')
    .max(DISPUTE_DESCRIPTION_MAX_LENGTH, 'tooLong'),
});

export type ReportInput = z.input<typeof reportSchema>;
export type RatingInput = z.input<typeof ratingSchema>;
export type DisputeInput = z.input<typeof disputeSchema>;

/** Clés de formulaire ajoutées par ces schémas (contrôle des fichiers de langue). */
export const MODERATION_FORM_MESSAGE_KEYS = [
  'reasonRequired',
  'starsRequired',
  'disputeTooShort',
] as const;

/** Corps JSON envoyé à `POST /api/v1/reports` (commentaire vide omis). */
export function reportRequestBody(
  targetType: ReportTargetType,
  targetId: string,
  values: { reason: ReportReason; comment: string },
) {
  const comment = values.comment.trim();
  return { targetType, targetId, reason: values.reason, ...(comment ? { comment } : {}) };
}

/** Corps JSON envoyé à `POST /api/v1/orders/{id}/rating` (commentaire vide omis). */
export function ratingRequestBody(values: { stars: number; comment: string }) {
  const comment = values.comment.trim();
  return { stars: values.stars, ...(comment ? { comment } : {}) };
}

/**
 * Litige proposé sur une commande non annulée ; le délai de 30 jours après la fin est vérifié par
 * le serveur (`DISPUTE_NOT_ALLOWED`).
 */
export function canOfferDispute(order: { status?: string }): boolean {
  return !!order.status && order.status !== 'CANCELLED';
}

/** Pièce d'identité : types acceptés par `POST /me/verification/documents`, et taille maximale. */
export const IDENTITY_DOCUMENT_CONTENT_TYPE = 'image/jpeg';
/** Taille maximale d'une pièce envoyée (comme le serveur : 8 Mo). */
export const IDENTITY_DOCUMENT_MAX_BYTES = 8 * 1024 * 1024;
/** Côté le plus long et qualité JPEG de la photo envoyée (comme les photos d'annonce). */
export const IDENTITY_PHOTO_MAX_SIDE = 1280;
export const IDENTITY_PHOTO_QUALITY = 0.7;

export type AccountVerificationStatus = 'UNVERIFIED' | 'PENDING' | 'VERIFIED' | 'REJECTED';

/** Nouvelle demande possible : jamais envoyée, ou refusée. */
export function canRequestVerification(status: AccountVerificationStatus | undefined): boolean {
  return status === 'UNVERIFIED' || status === 'REJECTED';
}
