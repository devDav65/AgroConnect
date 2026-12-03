import { createApiClient, type ApiClient } from '@agriconnect/api-client';
import { NETWORK_PROBLEM, toProblem, type Problem } from '@agriconnect/shared';
import { API_URL } from '@/config';
import { getDeviceId } from '@/auth/device-id';
import { secureTokenStore } from '@/auth/secure-storage';
import { createTokenManager, type RefreshResult } from '@/auth/token-manager';
import { useAuthStore } from '@/auth/auth-store';

/** Client sans authentification : uniquement pour `/auth/refresh` (pas de boucle). */
const rawClient = createApiClient(API_URL);

async function refresh(refreshToken: string): Promise<RefreshResult> {
  const deviceId = await getDeviceId();
  try {
    const { data, response } = await rawClient.POST('/api/v1/auth/refresh', {
      body: { refreshToken, deviceId },
    });
    if (data?.accessToken && data.refreshToken) {
      return {
        ok: true,
        tokens: {
          accessToken: data.accessToken,
          refreshToken: data.refreshToken,
          accessTokenExpiresAt: data.accessTokenExpiresAt,
        },
      };
    }
    // 401 (INVALID_REFRESH_TOKEN, REFRESH_TOKEN_REUSED) ou 400 : le jeton ne servira plus.
    // 429 et 5xx : le serveur n'a pas tranché, on garde les jetons.
    const rejected = response.status === 401 || response.status === 400;
    return { ok: false, kind: rejected ? 'rejected' : 'network' };
  } catch {
    return { ok: false, kind: 'network' };
  }
}

export const tokenManager = createTokenManager({
  store: secureTokenStore,
  refresh,
  onSessionExpired: () => useAuthStore.getState().signedOut('sessionExpired'),
});

/** Client typé de l'API : jeton ajouté, rafraîchi et rejoué automatiquement. */
export const api: ApiClient = createApiClient(API_URL, { fetch: tokenManager.authFetch });

export type Result<T> = { ok: true; data: T } | { ok: false; problem: Problem };

/**
 * Exécute un appel et le réduit à un résultat affichable : succès, ou `Problem` (code métier à
 * traduire). Ne lève jamais : une coupure réseau devient `NETWORK`.
 */
export async function call<T>(
  request: () => Promise<{ data?: T; error?: unknown; response: Response }>,
): Promise<Result<T>> {
  try {
    const { data, error, response } = await request();
    if (response.ok) return { ok: true, data: data as T };
    return { ok: false, problem: toProblem(response.status, error) };
  } catch {
    return { ok: false, problem: NETWORK_PROBLEM };
  }
}
