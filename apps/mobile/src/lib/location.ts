import * as Location from 'expo-location';
import type { GeoPoint } from '@/lib/search-filters';

export type PositionResult =
  { ok: true; point: GeoPoint } | { ok: false; reason: 'denied' | 'unavailable' };

/**
 * Position actuelle, demandée seulement quand l'utilisateur le choisit (ADR 0008). Précision
 * moyenne : suffisante pour situer un village ou une distance au km, et plus rapide.
 */
export async function currentPosition(): Promise<PositionResult> {
  try {
    const permission = await Location.requestForegroundPermissionsAsync();
    if (permission.status !== 'granted') return { ok: false, reason: 'denied' };
    const position = await Location.getCurrentPositionAsync({
      accuracy: Location.Accuracy.Balanced,
    });
    return {
      ok: true,
      point: { latitude: position.coords.latitude, longitude: position.coords.longitude },
    };
  } catch {
    return { ok: false, reason: 'unavailable' };
  }
}
