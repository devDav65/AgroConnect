import Constants from 'expo-constants';

const BACKEND_PORT = 8080;

/**
 * URL du backend.
 * 1. EXPO_PUBLIC_API_URL si défini (ex. http://192.168.1.10:8080).
 * 2. En développement : même machine que le serveur Metro (hostUri d'Expo), port 8080.
 *    Un téléphone Android sur le même Wi-Fi joint ainsi le backend sans configuration.
 * 3. Repli : localhost (émulateur avec `adb reverse`).
 */
function resolveApiUrl(): string {
  const fromEnv = process.env.EXPO_PUBLIC_API_URL;
  if (fromEnv) {
    return fromEnv.replace(/\/+$/, '');
  }
  const host = Constants.expoConfig?.hostUri?.split(':')[0];
  if (host) {
    return `http://${host}:${BACKEND_PORT}`;
  }
  return `http://localhost:${BACKEND_PORT}`;
}

export const API_URL = resolveApiUrl();
