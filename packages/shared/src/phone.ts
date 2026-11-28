import { z } from 'zod';

/**
 * Numéros de téléphone togolais au format E.164 : +228 suivi de 8 chiffres (CLAUDE.md §4.2).
 * Seuls le format et la longueur sont vérifiés : les préfixes d'opérateurs ne sont pas codés en
 * dur (TODO(verify) : plan de numérotation officiel de l'ARCEP Togo).
 */
export const TOGO_COUNTRY_CODE = '+228';
const TOGO_E164 = /^\+228\d{8}$/;

/**
 * Normalise une saisie utilisateur (« 90 12 34 56 », « 0022890123456 », « +228 90-12-34-56 »)
 * en E.164. Renvoie null si le numéro n'est pas un numéro togolais valide.
 */
export function normalizeTgPhone(input: string): string | null {
  const compact = input.replace(/[\s.\-()]/g, '');
  let digits: string;
  if (compact.startsWith('+228')) {
    digits = compact.slice(4);
  } else if (compact.startsWith('00228')) {
    digits = compact.slice(5);
  } else if (compact.startsWith('228') && compact.length === 11) {
    digits = compact.slice(3);
  } else {
    digits = compact;
  }
  const e164 = `${TOGO_COUNTRY_CODE}${digits}`;
  return TOGO_E164.test(e164) ? e164 : null;
}

export function isValidTgPhone(value: string): boolean {
  return TOGO_E164.test(value);
}

/** Affichage lisible : +228 90 12 34 56. */
export function formatTgPhone(e164: string): string {
  if (!isValidTgPhone(e164)) {
    return e164;
  }
  const d = e164.slice(4);
  return `${TOGO_COUNTRY_CODE} ${d.slice(0, 2)} ${d.slice(2, 4)} ${d.slice(4, 6)} ${d.slice(6, 8)}`;
}

/** Schéma zod : accepte une saisie libre et produit le numéro E.164 normalisé. */
export const tgPhoneSchema = z
  .string()
  .trim()
  .transform((value, ctx) => {
    const normalized = normalizeTgPhone(value);
    if (normalized === null) {
      ctx.addIssue({ code: 'custom', message: 'phone.invalid' });
      return z.NEVER;
    }
    return normalized;
  });
