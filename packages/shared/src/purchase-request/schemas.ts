import { z } from 'zod';
import { addDaysIso, priceXofField, quantityField, todayIso } from '../listing/schemas';

/**
 * Saisie d'une demande d'achat (ADR 0009), mobile et web. Messages : clés de traduction
 * (namespace `forms` / `Forms`). Le backend reste seul juge.
 */

export const PURCHASE_REQUEST_MESSAGE_MAX_LENGTH = 500;
export const PURCHASE_REQUEST_MAX_HORIZON_DAYS = 366;

const ISO_DATE = /^\d{4}-\d{2}-\d{2}$/;
const codeField = z.string().regex(/^[A-Z][A-Z0-9_]*$/, 'required');

/** Prix proposé facultatif : vide → `null`, sinon entier FCFA strictement positif. */
const optionalPriceField = z
  .string()
  .trim()
  .transform((value, ctx) => {
    if (value === '') return null;
    const parsed = priceXofField.safeParse(value);
    if (!parsed.success) {
      ctx.addIssue({ code: 'custom', message: 'priceInvalid' });
      return z.NEVER;
    }
    return parsed.data;
  });

function requestFields(today: string) {
  return {
    quantity: quantityField,
    unitCode: codeField,
    proposedPriceXof: optionalPriceField,
    neededBy: z
      .string()
      .regex(ISO_DATE, 'dateInvalid')
      .nullable()
      .refine((value) => value === null || value >= today, 'neededByPast')
      .refine(
        (value) => value === null || value <= addDaysIso(today, PURCHASE_REQUEST_MAX_HORIZON_DAYS),
        'neededByTooFar',
      ),
    message: z.string().trim().max(PURCHASE_REQUEST_MESSAGE_MAX_LENGTH, 'tooLong'),
  };
}

/** Demande ciblée, depuis la fiche d'une annonce ; `today` injectable pour les tests. */
export function purchaseRequestSchema(today: string = todayIso()) {
  return z.object(requestFields(today));
}

/** Besoin ouvert : produit et région de livraison obligatoires. */
export function openNeedSchema(today: string = todayIso()) {
  return z.object({
    ...requestFields(today),
    categoryCode: codeField,
    productCode: codeField,
    regionCode: codeField,
  });
}

export type PurchaseRequestInput = z.input<ReturnType<typeof purchaseRequestSchema>>;
export type PurchaseRequestValues = z.output<ReturnType<typeof purchaseRequestSchema>>;
export type OpenNeedInput = z.input<ReturnType<typeof openNeedSchema>>;
export type OpenNeedValues = z.output<ReturnType<typeof openNeedSchema>>;
