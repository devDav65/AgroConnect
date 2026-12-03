'use client';

import { useTranslations } from 'next-intl';
import { useSyncExternalStore } from 'react';
import { Alert } from '@/components/ui/alert';

function subscribe(callback: () => void) {
  window.addEventListener('online', callback);
  window.addEventListener('offline', callback);
  return () => {
    window.removeEventListener('online', callback);
    window.removeEventListener('offline', callback);
  };
}

/** `true` quand le navigateur se sait hors ligne (rendu serveur : en ligne). */
export function useIsOffline(): boolean {
  return useSyncExternalStore(
    subscribe,
    () => !navigator.onLine,
    () => false,
  );
}

/** Bandeau affiché tant que le navigateur est hors ligne. */
export function NetworkBanner() {
  const t = useTranslations('Network');
  if (!useIsOffline()) return null;
  return (
    <div className="mx-auto w-full max-w-5xl px-4 pt-3">
      <Alert tone="offline" title={t('offlineTitle')}>
        {t('offlineMessage')}
      </Alert>
    </div>
  );
}
