import { z } from 'zod';
import { normalizeTgPhone } from '../phone';

/**
 * Schémas des formulaires de l'identité, communs au mobile et au web (et revalidés par le BFF
 * web). Les messages sont des clés de traduction (namespace `forms` / `Forms`), jamais du texte.
 * Le backend reste seul juge : ces règles ne font qu'éviter un aller-retour réseau.
 */

/** Rôles que l'utilisateur peut choisir lui-même à l'inscription (les autres : par un admin). */
export const SELF_ASSIGNABLE_ROLES = ['PRODUCER', 'BUYER', 'SUPPLIER', 'TRANSPORTER'] as const;
export type SelfAssignableRole = (typeof SELF_ASSIGNABLE_ROLES)[number];

export const PASSWORD_MIN_LENGTH = 8;
export const PASSWORD_MAX_LENGTH = 128;
export const DISPLAY_NAME_MAX_LENGTH = 100;
export const OTP_LENGTH = 6;

/** Saisie libre (« 90 12 34 56 ») → numéro E.164 (+22890123456). */
export const phoneField = z
  .string()
  .trim()
  .min(1, 'required')
  .transform((value, ctx) => {
    const e164 = normalizeTgPhone(value);
    if (!e164) {
      ctx.addIssue({ code: 'custom', message: 'phoneInvalid' });
      return z.NEVER;
    }
    return e164;
  });

export const newPasswordField = z
  .string()
  .min(PASSWORD_MIN_LENGTH, 'passwordTooShort')
  .max(PASSWORD_MAX_LENGTH, 'passwordTooLong');

export const displayNameField = z
  .string()
  .trim()
  .min(1, 'required')
  .max(DISPLAY_NAME_MAX_LENGTH, 'tooLong');

export const otpField = z
  .string()
  .trim()
  .regex(new RegExp(`^\\d{${OTP_LENGTH}}$`), 'otpInvalid');

export const rolesSchema = z.object({
  roles: z.array(z.enum(SELF_ASSIGNABLE_ROLES)).min(1, 'rolesRequired'),
});

export const loginSchema = z.object({
  phone: phoneField,
  password: z.string().min(1, 'required').max(PASSWORD_MAX_LENGTH, 'passwordTooLong'),
});

/** Nouveau mot de passe saisi deux fois. */
export const newPasswordSchema = z
  .object({ password: newPasswordField, confirmation: z.string() })
  .refine((value) => value.password === value.confirmation, {
    message: 'passwordMismatch',
    path: ['confirmation'],
  });

/** Étape « informations » de l'inscription. */
export const registerInfoSchema = z
  .object({
    displayName: displayNameField,
    phone: phoneField,
    password: newPasswordField,
    confirmation: z.string(),
    acceptTerms: z.boolean().refine((value) => value, 'termsRequired'),
  })
  .refine((value) => value.password === value.confirmation, {
    message: 'passwordMismatch',
    path: ['confirmation'],
  });

export const phoneSchema = z.object({ phone: phoneField });

export const otpSchema = z.object({ otp: otpField });

export const profileSchema = z.object({ displayName: displayNameField });

export const changePasswordSchema = z
  .object({
    currentPassword: z.string().min(1, 'required').max(PASSWORD_MAX_LENGTH, 'passwordTooLong'),
    password: newPasswordField,
    confirmation: z.string(),
  })
  .refine((value) => value.password === value.confirmation, {
    message: 'passwordMismatch',
    path: ['confirmation'],
  });

/** Corps complet envoyé à l'inscription (revalidation côté BFF web). */
export const registerRequestSchema = z.object({
  displayName: displayNameField,
  phone: phoneField,
  password: newPasswordField,
  otp: otpField,
  roles: rolesSchema.shape.roles,
  acceptTerms: z.literal(true),
});

export const passwordResetRequestSchema = z.object({
  phone: phoneField,
  newPassword: newPasswordField,
  otp: otpField,
});

export const otpRequestSchema = z.object({
  phone: phoneField,
  purpose: z.enum(['SIGNUP', 'PASSWORD_RESET']),
});

/** Clés de traduction utilisées par les schémas ci-dessus (contrôle des fichiers de langue). */
export const FORM_MESSAGE_KEYS = [
  'required',
  'tooLong',
  'phoneInvalid',
  'passwordTooShort',
  'passwordTooLong',
  'passwordMismatch',
  'termsRequired',
  'rolesRequired',
  'otpInvalid',
] as const;
