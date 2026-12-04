import { z } from 'zod';
import { normalizeTgPhone } from '@agriconnect/shared';

/**
 * Schémas des formulaires du back-office, utilisés côté navigateur (react-hook-form) et de
 * nouveau dans les actions serveur. Les messages sont des clés de traduction (namespace `Forms`).
 */
export const loginSchema = z.object({
  phone: z
    .string()
    .trim()
    .transform((value, ctx) => {
      const e164 = normalizeTgPhone(value);
      if (!e164) {
        ctx.addIssue({ code: 'custom', message: 'phoneInvalid' });
        return z.NEVER;
      }
      return e164;
    }),
  password: z.string().min(1, 'required').max(128, 'tooLong'),
});

export const newPasswordSchema = z
  .object({
    newPassword: z.string().min(8, 'passwordTooShort').max(128, 'tooLong'),
    confirmation: z.string(),
  })
  .refine((value) => value.newPassword === value.confirmation, {
    message: 'passwordMismatch',
    path: ['confirmation'],
  });

/** Code à 6 chiffres ou code de secours (XXXXX-XXXXX). */
export const mfaCodeSchema = z.object({
  code: z
    .string()
    .trim()
    .regex(/^(\d{6}|[A-Za-z0-9]{5}-?[A-Za-z0-9]{5})$/, 'codeInvalid'),
});

export const reasonSchema = z.object({
  reason: z.string().trim().min(3, 'reasonTooShort').max(500, 'tooLong'),
});

/** Motif d'une mesure de modération (refus, retrait, masquage, suspension) : 3 à 300 caractères. */
export const moderationReasonSchema = z.object({
  reason: z.string().trim().min(3, 'reasonTooShort').max(300, 'tooLong'),
});

/** Note interne facultative d'un classement sans suite (500 caractères au plus). */
export const dismissalNoteSchema = z.object({
  reason: z.string().trim().max(500, 'tooLong'),
});

/** Conclusion d'un litige, montrée aux deux parties : 3 à 1000 caractères. */
export const conclusionSchema = z.object({
  reason: z.string().trim().min(3, 'conclusionTooShort').max(1000, 'tooLong'),
});

export const INTERNAL_ROLES = ['SUPER_ADMIN', 'ADMIN', 'MODERATOR', 'SUPPORT'] as const;

export const createAdminSchema = z.object({
  phone: loginSchema.shape.phone,
  displayName: z.string().trim().min(1, 'required').max(100, 'tooLong'),
  role: z.enum(INTERNAL_ROLES),
});

/** Référentiels (lot 5) : mêmes limites que le backend (`CatalogCommands`, `LocalizedText`). */
export const CATALOG_KINDS = ['category', 'product', 'unit'] as const;
export type CatalogKind = (typeof CATALOG_KINDS)[number];

const catalogName = z.string().trim().max(80, 'tooLong');

export const catalogFieldsSchema = z.object({
  nameFr: catalogName.min(1, 'required'),
  nameEe: catalogName,
  nameKbp: catalogName,
  sortOrder: z
    .string()
    .trim()
    .regex(/^\d{1,4}$/, 'sortOrderInvalid')
    .transform(Number),
});

/** Code stable : majuscules, chiffres et soulignés ; 32 caractères pour une unité, 48 sinon. */
export function catalogCodeSchema(kind: CatalogKind) {
  return z
    .string()
    .trim()
    .max(kind === 'unit' ? 32 : 48, 'tooLong')
    .regex(/^[A-Z][A-Z0-9_]*$/, 'catalogCodeInvalid');
}

/** Facteur vers le kg : vide (pas de conversion fiable) ou décimal > 0, 3 décimales au plus. */
const KG_FACTOR = /^(0|[1-9]\d{0,10})(\.\d{1,3})?$/;

export const kgFactorSchema = z
  .string()
  .trim()
  .refine(
    (value) => value === '' || (KG_FACTOR.test(value) && Number(value) > 0),
    'kgFactorInvalid',
  );

/** Schéma du formulaire de création ou de modification d'un élément de référentiel. */
export function catalogFormSchema(kind: CatalogKind, mode: 'create' | 'update') {
  return catalogFieldsSchema.extend({
    code: mode === 'create' ? catalogCodeSchema(kind) : z.string(),
    categoryId: kind === 'product' ? z.uuid('required') : z.string(),
    kgFactor: kind === 'unit' && mode === 'create' ? kgFactorSchema : z.string(),
  });
}

export type CatalogFormInput = z.input<ReturnType<typeof catalogFormSchema>>;
export type CatalogFormOutput = z.output<ReturnType<typeof catalogFormSchema>>;

/** Résultat d'une action serveur : succès, ou code d'erreur métier à traduire (`Errors`). */
export type ActionResult<T = null> =
  { ok: true; data: T } | { ok: false; code: string; remainingAttempts?: number };
