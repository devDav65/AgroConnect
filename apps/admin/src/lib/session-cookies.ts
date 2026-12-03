/**
 * Cookies de session du back-office (ADR 0005) : `__Host-`, httpOnly, Secure, SameSite=Strict,
 * Path=/. Aucun jeton n'est lisible par le JavaScript du navigateur.
 */
export const ACCESS_COOKIE = '__Host-ac_admin_at';
export const REFRESH_COOKIE = '__Host-ac_admin_rt';
export const CHALLENGE_COOKIE = '__Host-ac_admin_ch';

/** Durée de vie maximale d'une session admin côté backend (8 h). */
export const SESSION_MAX_AGE_SECONDS = 8 * 60 * 60;
export const CHALLENGE_MAX_AGE_SECONDS = 5 * 60;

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
};

/** Options des deux cookies de jetons, à partir de la réponse du backend. */
export function tokenCookies(tokens: TokenPair, now: number) {
  const accessExpires = tokens.accessTokenExpiresAt ? Date.parse(tokens.accessTokenExpiresAt) : now;
  return [
    {
      name: ACCESS_COOKIE,
      value: tokens.accessToken ?? '',
      ...baseCookie,
      maxAge: Math.max(0, Math.floor((accessExpires - now) / 1000)),
    },
    {
      name: REFRESH_COOKIE,
      value: tokens.refreshToken ?? '',
      ...baseCookie,
      maxAge: SESSION_MAX_AGE_SECONDS,
    },
  ];
}
