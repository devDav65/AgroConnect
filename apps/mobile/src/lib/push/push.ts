import type { Href } from 'expo-router';
import * as Notifications from 'expo-notifications';
import { AndroidImportance } from 'expo-notifications';
import { secureValues } from '@/auth/secure-storage';
import { notificationHref } from '@/lib/notification-target';
import { pushSupported, registerToken, unregisterDevice } from './push-device';

export { pushSupported, registerToken, unregisterDevice };

/**
 * Notifications push (ADR 0013) : Android seulement, dans un development build ou une version
 * publiée (pas dans Expo Go). L'utilisateur les active depuis « Compte » ; l'appareil est enregistré
 * après la connexion et à chaque démarrage, retiré à la déconnexion.
 */

/** Canal Android, le même que celui indiqué par le serveur (`FcmPushSender.ANDROID_CHANNEL`). */
export const PUSH_CHANNEL = 'default';

export type PushStatus = 'unsupported' | 'off' | 'denied' | 'on';

async function enabled(): Promise<boolean> {
  return (await secureValues.getPushEnabled().catch(() => null)) === '1';
}

async function permissionGranted(): Promise<boolean> {
  const permission = await Notifications.getPermissionsAsync();
  return permission.granted;
}

export async function pushStatus(): Promise<PushStatus> {
  if (!pushSupported()) return 'unsupported';
  if (!(await enabled())) return 'off';
  return (await permissionGranted()) ? 'on' : 'denied';
}

async function ensureChannel(name: string) {
  await Notifications.setNotificationChannelAsync(PUSH_CHANNEL, {
    name,
    importance: AndroidImportance.DEFAULT,
  });
}

/** Jeton FCM de l'appareil, ou `null` (projet Firebase absent du build, service indisponible). */
async function deviceToken(): Promise<string | null> {
  try {
    const token = await Notifications.getDevicePushTokenAsync();
    return typeof token.data === 'string' && token.data ? token.data : null;
  } catch {
    return null;
  }
}

/** Au démarrage (connecté) : réenregistre l'appareil si le push est activé et autorisé. */
export async function syncPushRegistration(channelName: string): Promise<void> {
  if ((await pushStatus()) !== 'on') return;
  await ensureChannel(channelName);
  const token = await deviceToken();
  if (token) await registerToken(token);
}

/**
 * Demande l'autorisation (après l'explication à l'écran), puis enregistre l'appareil. Renvoie le
 * nouvel état ; `'unsupported'` si aucun jeton n'est disponible.
 */
export async function enablePush(channelName: string): Promise<PushStatus> {
  if (!pushSupported()) return 'unsupported';
  await ensureChannel(channelName);
  const permission = await Notifications.requestPermissionsAsync();
  if (!permission.granted) return 'denied';
  const token = await deviceToken();
  if (!token) return 'unsupported';
  if (!(await registerToken(token))) throw new Error('PUSH_REGISTRATION_FAILED');
  await secureValues.setPushEnabled(true);
  return 'on';
}

/** Coupe le push sur cet appareil : retiré côté serveur, choix gardé. */
export async function disablePush(): Promise<void> {
  await secureValues.setPushEnabled(false);
  await unregisterDevice();
}

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

/** Écran à ouvrir pour un push : données du serveur vérifiées (sujet connu, identifiant UUID). */
export function pushHref(data: Record<string, unknown> | null | undefined): Href | null {
  const subjectType = data?.subjectType;
  const subjectId = data?.subjectId;
  if (typeof subjectType !== 'string' || typeof subjectId !== 'string' || !UUID.test(subjectId)) {
    return null;
  }
  return notificationHref({ subjectType, subjectId } as Parameters<typeof notificationHref>[0]);
}
