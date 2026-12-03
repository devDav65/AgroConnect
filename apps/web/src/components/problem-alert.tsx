'use client';

import { errorMessageKey, type Problem } from '@agriconnect/shared';
import { useTranslations } from 'next-intl';
import type { ReactNode } from 'react';
import { Alert } from '@/components/ui/alert';

/** Message compréhensible d'un `Problem` : code métier traduit, essais restants, délai. */
export function useProblemMessage() {
  const t = useTranslations('Errors');
  return (problem: Problem): string => {
    const parts = [t(errorMessageKey(problem))];
    if (problem.remainingAttempts !== undefined && problem.remainingAttempts > 0) {
      parts.push(t('remainingAttempts', { count: problem.remainingAttempts }));
    }
    if (problem.retryAfterSeconds !== undefined && problem.code !== 'OTP_RESEND_TOO_EARLY') {
      parts.push(t('retryAfter', { seconds: problem.retryAfterSeconds }));
    }
    return parts.join(' ');
  };
}

/** Traduction d'une clé d'erreur de formulaire (schémas zod de `@agriconnect/shared`). */
export function useFieldError() {
  const t = useTranslations('Forms');
  return (key: string | undefined) =>
    key ? (t.has(key as never) ? t(key as never) : t('required')) : undefined;
}

export function ProblemAlert({
  problem,
  children,
}: {
  problem: Problem | null | undefined;
  children?: ReactNode;
}) {
  const message = useProblemMessage();
  if (!problem) return null;
  return (
    <Alert tone="danger" data-testid="problem-alert">
      <p>{message(problem)}</p>
      {children}
    </Alert>
  );
}
