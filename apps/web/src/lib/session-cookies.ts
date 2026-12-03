/**
 * Cookies de session de apps/web : `__Host-`, httpOnly, Secure, SameSite=Strict, Path=/. Aucun
 * jeton n'est lisible par le JavaScript du navigateur (CLAUDE.md §4.4).
 */
export const ACCESS_COOKIE = '__Host-ac_at';
export const REFRESH_COOKIE = '__Host-ac_rt';
/** Identifiant du navigateur (ADR 0004) : UUID, envoyé à l'inscription, la connexion, le refresh. */
export const DEVICE_COOKIE = '__Host-ac_device';

export const DEVICE_MAX_AGE_SECONDS = 365 * 24 * 60 * 60;
/** Repli si le backend ne donne pas l'expiration du refresh token. */
const DEFAULT_REFRESH_MAX_AGE_SECONDS = 30 * 24 * 60 * 60;

export const baseCookie = {
  httpOnly: true,
  secure: true,
  sameSite: 'strict' as const,
  path: '/',
};

export type TokenPair = {
  accessToken?: string;
  accessTokenExpiresAt?: string;
  refreshToken?: string;
  refreshTokenExpiresAt?: string;
};

function secondsUntil(iso: string | undefined, now: number, fallback: number): number {
  const at = iso ? Date.parse(iso) : NaN;
  return Number.isFinite(at) ? Math.max(0, Math.floor((at - now) / 1000)) : fallback;
}

/** Options des deux cookies de jetons, à partir de la réponse du backend. */
export function tokenCookies(tokens: TokenPair, now: number) {
  return [
    {
      name: ACCESS_COOKIE,
      value: tokens.accessToken ?? '',
      ...baseCookie,
      maxAge: secondsUntil(tokens.accessTokenExpiresAt, now, 0),
    },
    {
      name: REFRESH_COOKIE,
      value: tokens.refreshToken ?? '',
      ...baseCookie,
      maxAge: secondsUntil(tokens.refreshTokenExpiresAt, now, DEFAULT_REFRESH_MAX_AGE_SECONDS),
    },
  ];
}

/**
 * Effacement d'un cookie `__Host-` : le navigateur n'accepte le Set-Cookie que s'il porte les
 * mêmes attributs (Secure, Path=/). `cookies.delete(name)` ne les pose pas : ne pas l'utiliser.
 */
export function expiredCookie(name: string) {
  return { name, value: '', ...baseCookie, maxAge: 0 };
}

/** Cookies à poser pour fermer la session dans le navigateur (le deviceId est conservé). */
export function clearedSessionCookies() {
  return [expiredCookie(ACCESS_COOKIE), expiredCookie(REFRESH_COOKIE)];
}

export function deviceCookie(deviceId: string) {
  return { name: DEVICE_COOKIE, value: deviceId, ...baseCookie, maxAge: DEVICE_MAX_AGE_SECONDS };
}

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

/** `deviceId` lu dans le cookie, s'il a la forme d'un UUID (sinon le backend refuserait). */
export function validDeviceId(value: string | undefined): string | undefined {
  return value && UUID.test(value) ? value : undefined;
}
