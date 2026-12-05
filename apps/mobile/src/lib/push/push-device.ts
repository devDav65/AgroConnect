import Constants, { ExecutionEnvironment } from 'expo-constants';
import { Platform } from 'react-native';
import { api, call } from '@/api/client';

/**
 * Appareil de la session côté serveur (ADR 0013), sans module natif de notifications : utilisable
 * depuis la déconnexion.
 */

/** Android, hors Expo Go (qui ne reçoit plus de push sur Android). */
export function pushSupported(): boolean {
  return (
    Platform.OS === 'android' && Constants.executionEnvironment !== ExecutionEnvironment.StoreClient
  );
}

export async function registerToken(token: string): Promise<boolean> {
  const result = await call(() =>
    api.PUT('/api/v1/me/push-devices/current', { body: { platform: 'ANDROID', token } }),
  );
  return result.ok;
}

/** Retire l'appareil de la session courante (déconnexion). Ne lève jamais. */
export async function unregisterDevice(): Promise<void> {
  if (!pushSupported()) return;
  await call(() => api.DELETE('/api/v1/me/push-devices/current'));
}
