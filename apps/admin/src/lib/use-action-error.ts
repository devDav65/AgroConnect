'use client';

import { useTranslations } from 'next-intl';

type Failure = { ok: false; code: string; remainingAttempts?: number };

/** Message traduit d'un échec d'action serveur (code métier du backend). */
export function useActionError() {
  const t = useTranslations('Errors');
  const tLogin = useTranslations('Login');
  return (failure: Failure): string => {
    const message = t.has(failure.code) ? t(failure.code) : t('UNKNOWN');
    return failure.remainingAttempts === undefined
      ? message
      : `${message} ${tLogin('remainingAttempts', { count: failure.remainingAttempts })}`;
  };
}

/** Traduction d'une clé d'erreur de validation (namespace Forms). */
export function useFieldError() {
  const t = useTranslations('Forms');
  return (key: string | undefined) => (key ? (t.has(key) ? t(key) : t('required')) : undefined);
}
