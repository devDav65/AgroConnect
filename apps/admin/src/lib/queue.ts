import { oneOf } from './format';

/** Valeur d'URL du filtre « Tous » quand la file a un statut par défaut. */
export const ALL = 'ALL';

/**
 * Statut demandé dans l'URL : absent → `fallback` (la file à traiter), `ALL` → aucun filtre,
 * valeur inconnue → `fallback`.
 */
export function statusFilter<T extends string>(
  value: unknown,
  allowed: readonly T[],
  fallback: T,
): T | typeof ALL {
  if (value === ALL) return ALL;
  return oneOf(value, allowed) ?? fallback;
}
