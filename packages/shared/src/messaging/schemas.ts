import { z } from 'zod';

/**
 * Messagerie et notifications in-app (ADR 0011), mobile et web. Messages de validation : clés de
 * traduction (namespace `forms` / `Forms`).
 */

export const MESSAGE_BODY_MAX_LENGTH = 1000;

export const messageSchema = z.object({
  body: z.string().trim().min(1, 'required').max(MESSAGE_BODY_MAX_LENGTH, 'tooLong'),
});

export type MessageInput = z.input<typeof messageSchema>;

export const NOTIFICATION_TYPES = [
  'PURCHASE_REQUEST_RECEIVED',
  'PURCHASE_REQUEST_ACCEPTED',
  'PURCHASE_REQUEST_DECLINED',
  'OFFER_RECEIVED',
  'NEGOTIATION_AGREED',
  'NEGOTIATION_BROKEN',
  'ORDER_DELIVERED',
  'ORDER_RECEIVED',
  'PAYMENT_DECLARED',
  'PAYMENT_CONFIRMED',
  'ORDER_CANCELLED',
  'MESSAGE_RECEIVED',
  'VERIFICATION_APPROVED',
  'VERIFICATION_REJECTED',
  'LISTING_REMOVED',
  'RATING_RECEIVED',
  'RATING_PUBLISHED',
  'DISPUTE_OPENED',
  'DISPUTE_CLOSED',
] as const;

export type NotificationType = (typeof NOTIFICATION_TYPES)[number];
export type NotificationSubject =
  'PURCHASE_REQUEST' | 'NEGOTIATION' | 'ORDER' | 'CONVERSATION' | 'ACCOUNT' | 'LISTING' | 'DISPUTE';

/** Type connu du client ; un type ajouté plus tard côté serveur reçoit un texte générique. */
export function isKnownNotificationType(type: string | undefined): type is NotificationType {
  return (NOTIFICATION_TYPES as readonly string[]).includes(type ?? '');
}

/**
 * Message à marquer « Lu » : le plus récent de mes messages (non supprimé) que l'autre partie a
 * lu. `messages` dans l'ordre de l'API (plus récents d'abord).
 */
export function readReceiptMessageId(
  messages: readonly { id?: string; mine?: boolean; deleted?: boolean; createdAt?: string }[],
  otherLastReadAt: string | null | undefined,
): string | null {
  if (!otherLastReadAt) return null;
  const readAt = Date.parse(otherLastReadAt);
  const latestMine = messages.find((m) => m.mine && !m.deleted);
  if (!latestMine?.id || !latestMine.createdAt) return null;
  return Date.parse(latestMine.createdAt) <= readAt ? latestMine.id : null;
}
