import type { TokenPair } from './session-cookies';

type Refresher = (refreshToken: string, deviceId: string | undefined) => Promise<TokenPair | null>;

/**
 * Déduplique les rafraîchissements : des requêtes simultanées du même navigateur (onglets,
 * préchargements) portent le même refresh token. Toutes reçoivent le résultat d'un seul échange,
 * gardé quelques secondes pour les requêtes arrivées juste après. Le `deviceId` du navigateur
 * (ADR 0004) couvre en plus une réponse perdue.
 *
 * Limite : la déduplication vit dans le processus Node (une seule instance de apps/web).
 */
export function createRefreshDeduplicator(refresh: Refresher, keepMs = 10_000) {
  const inFlight = new Map<string, { promise: Promise<TokenPair | null>; expiresAt: number }>();

  return function deduplicatedRefresh(
    refreshToken: string,
    deviceId: string | undefined,
    now = Date.now(),
  ) {
    for (const [key, entry] of inFlight) {
      if (entry.expiresAt <= now) inFlight.delete(key);
    }
    const existing = inFlight.get(refreshToken);
    if (existing) return existing.promise;
    const promise = refresh(refreshToken, deviceId).catch(() => null);
    inFlight.set(refreshToken, { promise, expiresAt: now + keepMs });
    return promise;
  };
}
