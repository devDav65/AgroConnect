import { z } from 'zod';

/** Offre envoyée par le navigateur ; le backend reste seul juge des règles métier. */
export const offerFields = z.object({
  quantity: z.string().max(16),
  unitPriceXof: z.number().int().positive(),
  deliveryDate: z.iso.date().optional(),
  note: z.string().max(300).optional(),
});

export const version = z.number().int().nonnegative();
