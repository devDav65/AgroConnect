import type { TokenPair } from './session-cookies';

type Refresher = (refreshToken: string) => Promise<TokenPair | null>;

/**
 * Déduplique les rafraîchissements : des requêtes simultanées du même navigateur portent le même
 * refresh token. Le backend applique la règle stricte (ADR 0003) : deux échanges du même jeton
 * révoqueraient la session. Toutes les requêtes reçoivent donc le résultat d'un seul échange,
 * gardé quelques secondes pour les requêtes arrivées juste après.
 *
 * Limite : la déduplication vit dans le processus Node. Avec plusieurs instances du back-office,
 * il faudrait un verrou partagé (Redis) ou la période de grâce de l'ADR 0004.
 */
export function createRefreshDeduplicator(refresh: Refresher, keepMs = 10_000) {
  const inFlight = new Map<string, { promise: Promise<TokenPair | null>; expiresAt: number }>();

  return function deduplicatedRefresh(refreshToken: string, now = Date.now()) {
    for (const [key, entry] of inFlight) {
      if (entry.expiresAt <= now) inFlight.delete(key);
    }
    const existing = inFlight.get(refreshToken);
    if (existing) return existing.promise;
    const promise = refresh(refreshToken).catch(() => null);
    inFlight.set(refreshToken, { promise, expiresAt: now + keepMs });
    return promise;
  };
}
