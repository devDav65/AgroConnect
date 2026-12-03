import { z } from 'zod';
import { addDaysIso, priceXofField, quantityField, todayIso } from '../listing/schemas';

/**
 * Négociation et commandes (ADR 0010), mobile et web. Messages : clés de traduction (namespace
 * `forms` / `Forms`). Le backend reste seul juge : prix et quantité d'une commande viennent
 * toujours de l'offre enregistrée côté serveur.
 */

export const OFFER_NOTE_MAX_LENGTH = 300;
export const ORDER_CANCEL_REASON_MAX_LENGTH = 300;
/** Date de livraison : au plus un an après aujourd'hui. */
export const OFFER_MAX_DELIVERY_DAYS = 366;

const ISO_DATE = /^\d{4}-\d{2}-\d{2}$/;

/** Offre (ouverture ou contre-offre) ; `today` injectable pour les tests. */
export function offerSchema(today: string = todayIso()) {
  return z.object({
    quantity: quantityField,
    unitPriceXof: priceXofField,
    deliveryDate: z
      .string()
      .regex(ISO_DATE, 'dateInvalid')
      .nullable()
      .refine((value) => value === null || value >= today, 'deliveryDatePast')
      .refine(
        (value) => value === null || value <= addDaysIso(today, OFFER_MAX_DELIVERY_DAYS),
        'deliveryDateTooFar',
      ),
    note: z.string().trim().max(OFFER_NOTE_MAX_LENGTH, 'tooLong'),
  });
}

export const cancelOrderSchema = z.object({
  reason: z.string().trim().min(1, 'required').max(ORDER_CANCEL_REASON_MAX_LENGTH, 'tooLong'),
});

export type OfferInput = z.input<ReturnType<typeof offerSchema>>;
export type OfferValues = z.output<ReturnType<typeof offerSchema>>;
export type CancelOrderInput = z.input<typeof cancelOrderSchema>;

const API_QUANTITY = /^(\d{1,11})(?:\.(\d{1,3}))?$/;

/**
 * Total d'une offre pour l'aperçu, calculé comme le serveur : quantité × prix, arrondi au franc
 * (demi supérieur). `null` si la quantité n'est pas une décimale valide de l'API.
 */
export function offerTotalXof(quantity: string, unitPriceXof: number): number | null {
  const match = API_QUANTITY.exec(quantity);
  if (!match || !Number.isSafeInteger(unitPriceXof)) return null;
  // BigInt() plutôt que des littéraux `1000n` : certaines applications ciblent < ES2020.
  const thousand = BigInt(1000);
  const milli = BigInt(match[1] ?? '0') * thousand + BigInt((match[2] ?? '').padEnd(3, '0'));
  const total = (milli * BigInt(unitPriceXof) + BigInt(500)) / thousand;
  return total <= BigInt(Number.MAX_SAFE_INTEGER) ? Number(total) : null;
}

export type TradeRole = 'BUYER' | 'SELLER';
export type OrderStatus = 'CONFIRMED' | 'DELIVERED' | 'RECEIVED' | 'COMPLETED' | 'CANCELLED';
export type PaymentStatus = 'NONE' | 'DECLARED' | 'CONFIRMED';
export type OrderAction = 'deliver' | 'receive' | 'declarePayment' | 'confirmPayment' | 'cancel';

/** Actions possibles sur une commande pour `role` (mêmes règles que le serveur). */
export function orderActions(
  order: { status: OrderStatus; paymentStatus: PaymentStatus },
  role: TradeRole,
): OrderAction[] {
  const { status, paymentStatus } = order;
  const actions: OrderAction[] = [];
  const open = status !== 'CANCELLED' && status !== 'COMPLETED';
  if (role === 'SELLER' && status === 'CONFIRMED') actions.push('deliver');
  if (role === 'BUYER' && status === 'DELIVERED') actions.push('receive');
  if (role === 'BUYER' && open && paymentStatus === 'NONE') actions.push('declarePayment');
  if (role === 'SELLER' && status !== 'CANCELLED' && paymentStatus === 'DECLARED') {
    actions.push('confirmPayment');
  }
  if (status === 'CONFIRMED' && paymentStatus !== 'CONFIRMED') actions.push('cancel');
  return actions;
}

/** Segment d'URL de l'API pour une action de commande. */
export const ORDER_ACTION_PATHS: Record<OrderAction, string> = {
  deliver: 'deliver',
  receive: 'receive',
  declarePayment: 'declare-payment',
  confirmPayment: 'confirm-payment',
  cancel: 'cancel',
};
