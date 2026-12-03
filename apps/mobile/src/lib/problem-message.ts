import { errorMessageKey, type Problem } from '@agriconnect/shared';
import type { TFunction } from 'i18next';
import { useTranslation } from 'react-i18next';

/**
 * Message compréhensible pour un `Problem` : traduction du code métier, plus le nombre d'essais
 * restants ou le délai d'attente quand le serveur les donne. Jamais de texte brut du serveur.
 */
export function problemMessage(t: TFunction, problem: Problem): string {
  const parts = [t(`errors.${errorMessageKey(problem)}`)];
  if (problem.remainingAttempts !== undefined && problem.remainingAttempts > 0) {
    parts.push(t('errors.remainingAttempts', { count: problem.remainingAttempts }));
  }
  if (problem.retryAfterSeconds !== undefined && problem.code !== 'OTP_RESEND_TOO_EARLY') {
    parts.push(t('errors.retryAfter', { seconds: problem.retryAfterSeconds }));
  }
  return parts.join(' ');
}

export function useProblemMessage() {
  const { t } = useTranslation();
  return (problem: Problem) => problemMessage(t, problem);
}

/** Traduction d'une clé d'erreur de formulaire (schémas zod de `@agriconnect/shared`). */
export function useFieldError() {
  const { t } = useTranslation();
  return (key: string | undefined) =>
    key ? t(`forms.${key}`, { defaultValue: t('forms.required') }) : undefined;
}
