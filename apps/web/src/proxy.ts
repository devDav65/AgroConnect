import { NextResponse, type NextRequest } from 'next/server';
import { createApiClient } from '@agriconnect/api-client';
import { needsRefresh } from '@/lib/jwt';
import { createRefreshDeduplicator } from '@/lib/refresh';
import {
  ACCESS_COOKIE,
  clearedSessionCookies,
  DEVICE_COOKIE,
  REFRESH_COOKIE,
  tokenCookies,
  validDeviceId,
  type TokenPair,
} from '@/lib/session-cookies';
import { storageOrigin } from '@/lib/storage-origin';

/** Pages réservées aux sessions ouvertes. */
const ACCOUNT_PATHS = ['/account'];
/** Route handlers qui agissent pour l'utilisateur connecté. */
const ACCOUNT_API_PATHS = ['/api/me'];
/** Pages inutiles une fois connecté : redirection vers le compte. */
const GUEST_PATHS = ['/login', '/register', '/forgot-password'];

const refreshOnce = createRefreshDeduplicator(
  async (refreshToken, deviceId): Promise<TokenPair | null> => {
    const client = createApiClient(process.env.BACKEND_URL ?? 'http://localhost:8080', {
      cache: 'no-store',
    });
    const { data } = await client.POST('/api/v1/auth/refresh', {
      body: { refreshToken, ...(deviceId ? { deviceId } : {}) },
    });
    return data ?? null;
  },
);

function matches(pathname: string, paths: string[]): boolean {
  return paths.some((path) => pathname === path || pathname.startsWith(`${path}/`));
}

const STORAGE_ORIGIN = storageOrigin();

function contentSecurityPolicy(nonce: string): string {
  const isDev = process.env.NODE_ENV === 'development';
  // style-src 'unsafe-inline' : certains composants (Base UI) posent des attributs style,
  // qu'un nonce ne couvre pas. Les scripts, eux, exigent le nonce.
  return [
    "default-src 'self'",
    `script-src 'self' 'nonce-${nonce}' 'strict-dynamic'${isDev ? " 'unsafe-eval'" : ''}`,
    "style-src 'self' 'unsafe-inline'",
    // Photos des annonces : URL signées servies par le stockage ; blob: pour l'aperçu local d'une
    // pièce d'identité avant envoi (jamais envoyée ailleurs que par l'URL pré-signée).
    `img-src 'self' data: blob:${STORAGE_ORIGIN ? ` ${STORAGE_ORIGIN}` : ''}`,
    "font-src 'self'",
    // Envoi d'une pièce d'identité : PUT direct vers le bucket privé par URL pré-signée (lot 10c).
    `connect-src 'self'${STORAGE_ORIGIN ? ` ${STORAGE_ORIGIN}` : ''}`,
    "object-src 'none'",
    "base-uri 'self'",
    "form-action 'self'",
    "frame-ancestors 'none'",
    ...(isDev ? [] : ['upgrade-insecure-requests']),
  ].join('; ');
}

/**
 * Proxy de apps/web : CSP avec nonce ; espace « compte » réservé aux sessions ; rafraîchissement
 * des jetons avant expiration (un seul échange par refresh token, avec le `deviceId` du
 * navigateur : ADR 0004).
 */
export async function proxy(request: NextRequest) {
  const nonce = Buffer.from(crypto.randomUUID()).toString('base64');
  const csp = contentSecurityPolicy(nonce);
  const { pathname, search } = request.nextUrl;
  const isAccountPage = matches(pathname, ACCOUNT_PATHS);
  const isAccountApi = matches(pathname, ACCOUNT_API_PATHS);

  const withHeaders = (response: NextResponse) => {
    response.headers.set('Content-Security-Policy', csp);
    return response;
  };
  const clearSession = (response: NextResponse) => {
    for (const cookie of clearedSessionCookies()) response.cookies.set(cookie);
    return withHeaders(response);
  };
  const signedOut = (expired: boolean) => {
    if (isAccountApi) {
      return clearSession(
        NextResponse.json(
          { ok: false, problem: { code: expired ? 'SESSION_EXPIRED' : 'UNAUTHENTICATED' } },
          { status: 401 },
        ),
      );
    }
    const url = new URL('/login', request.url);
    url.searchParams.set('next', pathname + search);
    if (expired) url.searchParams.set('expired', '1');
    return clearSession(NextResponse.redirect(url));
  };

  const accessToken = request.cookies.get(ACCESS_COOKIE)?.value;
  const refreshToken = request.cookies.get(REFRESH_COOKIE)?.value;

  let refreshed: TokenPair | null = null;
  if (isAccountPage || isAccountApi) {
    if (needsRefresh(accessToken, Date.now())) {
      if (!refreshToken) return signedOut(false);
      const deviceId = validDeviceId(request.cookies.get(DEVICE_COOKIE)?.value);
      refreshed = await refreshOnce(refreshToken, deviceId);
      if (!refreshed?.accessToken) return signedOut(true);
      // Les composants serveur et handlers de cette requête lisent déjà le nouveau jeton.
      request.cookies.set(ACCESS_COOKIE, refreshed.accessToken);
      request.cookies.set(REFRESH_COOKIE, refreshed.refreshToken ?? '');
    }
  } else if (matches(pathname, GUEST_PATHS) && (accessToken || refreshToken)) {
    if (accessToken && !needsRefresh(accessToken, Date.now())) {
      return withHeaders(NextResponse.redirect(new URL('/account', request.url)));
    }
  }

  const requestHeaders = new Headers(request.headers);
  requestHeaders.set('x-nonce', nonce);
  requestHeaders.set('Content-Security-Policy', csp);
  const response = NextResponse.next({ request: { headers: requestHeaders } });
  if (refreshed) {
    for (const cookie of tokenCookies(refreshed, Date.now())) response.cookies.set(cookie);
  }
  return withHeaders(response);
}

export const config = {
  // Les préchargements passent aussi par le proxy : ils doivent porter un jeton valide.
  matcher: ['/((?!_next/static|_next/image|favicon.ico).*)'],
};
