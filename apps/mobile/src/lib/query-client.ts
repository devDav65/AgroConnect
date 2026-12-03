import { createAsyncStoragePersister } from '@tanstack/query-async-storage-persister';
import { QueryClient, type Query } from '@tanstack/react-query';
import Storage from 'expo-sqlite/kv-store';

/**
 * Client TanStack Query et persistance du cache dans SQLite (ADR 0008) : le catalogue, les
 * dernières recherches et mes annonces restent consultables hors ligne, d'un lancement à l'autre.
 */
export const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      retry: 1,
      // Réseau lent et cher : pas de rechargement à chaque retour sur l'écran.
      staleTime: 60_000,
      // Gardé assez longtemps pour être restauré au prochain lancement.
      gcTime: 7 * 24 * 60 * 60 * 1000,
      networkMode: 'offlineFirst',
    },
  },
});

/** Racines des clés de requête persistées (rien d'autre n'est écrit sur le téléphone). */
const PERSISTED_ROOTS = new Set(['me', 'catalog', 'listings', 'my-listings']);

export function shouldPersist(query: Pick<Query, 'queryKey' | 'state'>): boolean {
  if (query.state.status !== 'success' || !PERSISTED_ROOTS.has(String(query.queryKey[0]))) {
    return false;
  }
  // Une recherche « près de moi » contient la position de l'acheteur : jamais écrite sur le disque.
  const filters = query.queryKey[2] as { near?: unknown } | undefined;
  return !(query.queryKey[1] === 'search' && filters?.near);
}

export const queryPersister = createAsyncStoragePersister({
  storage: Storage,
  key: 'agriconnect-query-cache',
  throttleTime: 2000,
});

/** Version du cache persisté : à incrémenter si la forme des données change. */
export const QUERY_CACHE_BUSTER = 'v1';
export const QUERY_CACHE_MAX_AGE = 7 * 24 * 60 * 60 * 1000;

/** Déconnexion : les données du compte précédent disparaissent, en mémoire et sur le téléphone. */
export async function clearQueryCache() {
  queryClient.clear();
  await queryPersister.removeClient();
}
