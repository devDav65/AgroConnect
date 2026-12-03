import { randomUUID } from 'expo-crypto';
import { secureValues } from './secure-storage';

let cached: Promise<string> | null = null;

/**
 * Identifiant de l'appareil (ADR 0004) : UUID créé au premier lancement, conservé dans le stockage
 * sécurisé, envoyé à l'inscription, à la connexion et à chaque rafraîchissement. Ce n'est pas un
 * identifiant matériel : il disparaît si l'application est désinstallée (Android).
 */
export function getDeviceId(): Promise<string> {
  cached ??= (async () => {
    const existing = await secureValues.getDeviceId();
    if (existing) return existing;
    const created = randomUUID();
    await secureValues.setDeviceId(created);
    return created;
  })().catch((error: unknown) => {
    cached = null; // nouvel essai au prochain appel
    throw error;
  });
  return cached;
}

/** Pour les tests uniquement. */
export function resetDeviceIdCache() {
  cached = null;
}
