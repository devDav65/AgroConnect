import { z } from 'zod';

/**
 * Saisie d'une annonce, étape par étape (mobile ; schémas réutilisables par le web). Les messages
 * sont des clés de traduction (namespace `forms` / `Forms`). Le backend reste seul juge : ces
 * règles évitent seulement un aller-retour réseau, ou un envoi hors ligne voué à l'échec.
 */

export const LISTING_MAX_PHOTOS = 5;
export const LISTING_DESCRIPTION_MAX_LENGTH = 1000;
export const LISTING_LOCALITY_MAX_LENGTH = 100;
export const LISTING_MAX_PRICE_XOF = 1_000_000_000_000;
/** Horizon maximal (jours) du début de disponibilité, et de la fin après le début. */
export const LISTING_MAX_HORIZON_DAYS = 366;

const QUANTITY = /^\d{1,11}(\.\d{1,3})?$/;
const ISO_DATE = /^\d{4}-\d{2}-\d{2}$/;

/** Date du jour au format ISO (heure de Lomé = UTC). */
export function todayIso(now: Date = new Date()): string {
  return now.toISOString().slice(0, 10);
}

/** `date` + `days` jours, au format ISO. */
export function addDaysIso(date: string, days: number): string {
  const value = new Date(`${date}T00:00:00Z`);
  value.setUTCDate(value.getUTCDate() + days);
  return value.toISOString().slice(0, 10);
}

/**
 * Quantité saisie (« 12,5 », « 50 ») → chaîne décimale de l'API (« 12.5 »), strictement positive,
 * 3 décimales au plus.
 */
export const quantityField = z
  .string()
  .trim()
  .min(1, 'required')
  .transform((value, ctx) => {
    const normalized = value.replace(/\s/g, '').replace(',', '.');
    if (!QUANTITY.test(normalized) || Number(normalized) <= 0) {
      ctx.addIssue({ code: 'custom', message: 'quantityInvalid' });
      return z.NEVER;
    }
    return normalized;
  });

/** Prix saisi (« 25 000 ») → entier FCFA strictement positif. */
export const priceXofField = z
  .string()
  .trim()
  .min(1, 'required')
  .transform((value, ctx) => {
    const digits = value.replace(/[\s.]/g, '');
    const amount = /^\d{1,13}$/.test(digits) ? Number(digits) : NaN;
    if (!Number.isSafeInteger(amount) || amount < 1 || amount > LISTING_MAX_PRICE_XOF) {
      ctx.addIssue({ code: 'custom', message: 'priceInvalid' });
      return z.NEVER;
    }
    return amount;
  });

const codeField = z.string().regex(/^[A-Z][A-Z0-9_]*$/, 'required');

export const listingProductSchema = z.object({
  categoryCode: codeField,
  productCode: codeField,
});

export const listingQuantitySchema = z.object({
  quantity: quantityField,
  unitCode: codeField,
  priceXof: priceXofField,
  negotiable: z.boolean(),
});

/** Disponibilité ; `today` injectable pour les tests. */
export function listingAvailabilitySchema(today: string = todayIso()) {
  return z
    .object({
      availableFrom: z.string().regex(ISO_DATE, 'dateInvalid'),
      availableUntil: z.string().regex(ISO_DATE, 'dateInvalid').nullable(),
    })
    .superRefine((value, ctx) => {
      if (value.availableFrom > addDaysIso(today, LISTING_MAX_HORIZON_DAYS)) {
        ctx.addIssue({ code: 'custom', path: ['availableFrom'], message: 'availableFromTooFar' });
      }
      const until = value.availableUntil;
      if (until === null) return;
      if (until < value.availableFrom) {
        ctx.addIssue({
          code: 'custom',
          path: ['availableUntil'],
          message: 'availableUntilBeforeFrom',
        });
      } else if (until < today) {
        ctx.addIssue({ code: 'custom', path: ['availableUntil'], message: 'availableUntilPast' });
      } else if (until > addDaysIso(value.availableFrom, LISTING_MAX_HORIZON_DAYS)) {
        ctx.addIssue({ code: 'custom', path: ['availableUntil'], message: 'availabilityTooLong' });
      }
    });
}

export const geoPointSchema = z.object({
  latitude: z.number().min(-90).max(90),
  longitude: z.number().min(-180).max(180),
});

export const listingPlaceSchema = z.object({
  regionCode: codeField,
  locality: z.string().trim().max(LISTING_LOCALITY_MAX_LENGTH, 'tooLong'),
  location: geoPointSchema.nullable(),
});

export const listingPhotosSchema = z.object({
  photos: z
    .array(z.string().min(1))
    .min(1, 'photosRequired')
    .max(LISTING_MAX_PHOTOS, 'photosTooMany'),
});

export const listingDescriptionSchema = z.object({
  description: z.string().trim().max(LISTING_DESCRIPTION_MAX_LENGTH, 'tooLong'),
});

const quantityFormatter = new Intl.NumberFormat('fr-FR', { maximumFractionDigits: 3 });

/** Quantité de l'API (« 12.500 ») → affichage français (« 12,5 »). */
export function formatQuantity(quantity: string): string {
  const value = Number(quantity);
  return Number.isFinite(value) ? quantityFormatter.format(value) : quantity;
}

/** Distance arrondie au km renvoyée par l'API → « à 12 km » / « à moins d'1 km » (clé + valeur). */
export function distanceLabel(distanceKm: number): {
  key: 'distanceUnder1' | 'distanceKm';
  km: number;
} {
  return distanceKm < 1 ? { key: 'distanceUnder1', km: 0 } : { key: 'distanceKm', km: distanceKm };
}
