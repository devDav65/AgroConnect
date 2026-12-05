import type { components } from '@agriconnect/api-client';
import type { SelfAssignableRole } from '@agriconnect/shared';
import * as Device from 'expo-device';
import { api, call, tokenManager, type Result } from '@/api/client';
import { getDeviceId } from './device-id';
import { useAuthStore } from './auth-store';
import { unregisterDevice } from '@/lib/push/push-device';

type TokenResponse = components['schemas']['TokenResponse'];

/** Nom lisible de l'appareil, affiché dans « Sessions actives » (ex. « TECNO Spark 10 »). */
function deviceName(): string | undefined {
  const name = [Device.manufacturer, Device.modelName].filter(Boolean).join(' ').trim();
  return name ? name.slice(0, 100) : undefined;
}

async function openSession(result: Result<TokenResponse>): Promise<Result<null>> {
  if (!result.ok) return result;
  const { accessToken, refreshToken, accessTokenExpiresAt } = result.data;
  if (!accessToken || !refreshToken) return { ok: false, problem: { code: 'UNKNOWN' } };
  await tokenManager.setTokens({ accessToken, refreshToken, accessTokenExpiresAt });
  useAuthStore.getState().signedIn();
  return { ok: true, data: null };
}

export async function requestOtp(phone: string, purpose: 'SIGNUP' | 'PASSWORD_RESET') {
  return call(() => api.POST('/api/v1/auth/otp', { body: { phone, purpose } }));
}

export async function login(phone: string, password: string) {
  const deviceId = await getDeviceId();
  return openSession(
    await call(() =>
      api.POST('/api/v1/auth/login', {
        body: { phone, password, deviceId, deviceName: deviceName() },
      }),
    ),
  );
}

export async function register(input: {
  displayName: string;
  phone: string;
  password: string;
  otp: string;
  roles: SelfAssignableRole[];
}) {
  const deviceId = await getDeviceId();
  return openSession(
    await call(() =>
      api.POST('/api/v1/auth/register', {
        body: { ...input, acceptTerms: true, deviceId, deviceName: deviceName() },
      }),
    ),
  );
}

export async function resetPassword(input: { phone: string; newPassword: string; otp: string }) {
  return call(() => api.POST('/api/v1/auth/password-reset', { body: input }));
}

/**
 * Déconnexion : révocation côté serveur si le réseau le permet, puis effacement local dans tous
 * les cas (même hors ligne : la session serveur expirera d'elle-même).
 */
export async function logout() {
  // Avant la révocation de la session : cet appareil ne recevra plus de push.
  await unregisterDevice();
  await call(() => api.POST('/api/v1/auth/logout'));
  await tokenManager.clear();
  useAuthStore.getState().signedOut('loggedOut');
}

/** Au démarrage : session présente dans le stockage sécurisé → connecté (même hors ligne). */
export async function restoreSession() {
  const tokens = await tokenManager.getTokens().catch(() => null);
  if (tokens) useAuthStore.getState().signedIn();
  else useAuthStore.getState().signedOut();
}
