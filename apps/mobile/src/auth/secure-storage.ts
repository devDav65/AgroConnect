import * as SecureStore from 'expo-secure-store';
import type { TokenPair, TokenStore } from './token-manager';

/**
 * Stockage sécurisé (Keystore Android / Keychain iOS). Seul endroit où vivent les jetons et le
 * `deviceId` : jamais d'AsyncStorage (non chiffré).
 */
const TOKENS_KEY = 'auth_tokens';
const DEVICE_ID_KEY = 'device_id';
const LANGUAGE_KEY = 'ui_language';
const PUSH_KEY = 'push_enabled';

const options: SecureStore.SecureStoreOptions = {
  keychainAccessible: SecureStore.AFTER_FIRST_UNLOCK_THIS_DEVICE_ONLY,
};

function isTokenPair(value: unknown): value is TokenPair {
  if (typeof value !== 'object' || value === null) return false;
  const v = value as Record<string, unknown>;
  return typeof v.accessToken === 'string' && typeof v.refreshToken === 'string';
}

export const secureTokenStore: TokenStore = {
  async load() {
    const raw = await SecureStore.getItemAsync(TOKENS_KEY, options);
    if (!raw) return null;
    try {
      const parsed: unknown = JSON.parse(raw);
      return isTokenPair(parsed) ? parsed : null;
    } catch {
      return null;
    }
  },
  async save(tokens) {
    const { accessToken, refreshToken, accessTokenExpiresAt } = tokens;
    await SecureStore.setItemAsync(
      TOKENS_KEY,
      JSON.stringify({ accessToken, refreshToken, accessTokenExpiresAt }),
      options,
    );
  },
  async clear() {
    await SecureStore.deleteItemAsync(TOKENS_KEY, options);
  },
};

export const secureValues = {
  getDeviceId: () => SecureStore.getItemAsync(DEVICE_ID_KEY, options),
  setDeviceId: (value: string) => SecureStore.setItemAsync(DEVICE_ID_KEY, value, options),
  getLanguage: () => SecureStore.getItemAsync(LANGUAGE_KEY, options),
  setLanguage: (value: string) => SecureStore.setItemAsync(LANGUAGE_KEY, value, options),
  /** Push choisi par l'utilisateur sur cet appareil (ADR 0013) : `'1'` activé, sinon non. */
  getPushEnabled: () => SecureStore.getItemAsync(PUSH_KEY, options),
  setPushEnabled: (value: boolean) =>
    SecureStore.setItemAsync(PUSH_KEY, value ? '1' : '0', options),
};
