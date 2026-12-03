import { useQueryClient } from '@tanstack/react-query';
import { useNetworkState } from 'expo-network';
import { useCallback, useEffect } from 'react';
import { AppState } from 'react-native';
import { useMe } from '@/lib/account';
import { runOutbox } from './outbox';

/** Envoie maintenant les annonces en attente, puis rafraîchit les listes concernées. */
export function useSyncNow() {
  const queryClient = useQueryClient();
  const ownerId = useMe().data?.id;
  return useCallback(async () => {
    if (!ownerId) return;
    try {
      const summary = await runOutbox(ownerId);
      if (summary && (summary.sent > 0 || summary.needsFix > 0)) {
        await queryClient.invalidateQueries({ queryKey: ['my-listings'] });
        await queryClient.invalidateQueries({ queryKey: ['listings'] });
      }
    } finally {
      await queryClient.invalidateQueries({ queryKey: ['drafts'] });
    }
  }, [ownerId, queryClient]);
}

/**
 * Déclencheurs automatiques (ADR 0008), montés une seule fois dans l'espace connecté : ouverture,
 * retour du réseau, application revenue au premier plan.
 */
export function useOutboxTriggers() {
  const syncNow = useSyncNow();
  const connected = useNetworkState().isConnected;

  useEffect(() => {
    if (connected !== false) void syncNow();
  }, [connected, syncNow]);

  useEffect(() => {
    const subscription = AppState.addEventListener('change', (state) => {
      if (state === 'active') void syncNow();
    });
    return () => subscription.remove();
  }, [syncNow]);
}
