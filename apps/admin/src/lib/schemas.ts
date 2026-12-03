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

export const INTERNAL_ROLES = ['SUPER_ADMIN', 'ADMIN', 'MODERATOR', 'SUPPORT'] as const;

export const createAdminSchema = z.object({
  phone: loginSchema.shape.phone,
  displayName: z.string().trim().min(1, 'required').max(100, 'tooLong'),
  role: z.enum(INTERNAL_ROLES),
});

/** Résultat d'une action serveur : succès, ou code d'erreur métier à traduire (`Errors`). */
export type ActionResult<T = null> =
  { ok: true; data: T } | { ok: false; code: string; remainingAttempts?: number };
