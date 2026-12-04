import { NextResponse, type NextRequest } from 'next/server';
import { createApiClient } from '@agriconnect/api-client';
import { needsRefresh } from '@/lib/jwt';
import { storageOrigin } from '@/lib/moderation';
import { createRefreshDeduplicator } from '@/lib/refresh';
import { ACCESS_COOKIE, REFRESH_COOKIE, tokenCookies, type TokenPair } from '@/lib/session-cookies';

/** Pages accessibles sans session. */
const PUBLIC_PATHS = ['/login', '/status'];

const refreshOnce = createRefreshDeduplicator(async (refreshToken): Promise<TokenPair | null> => {
  const client = createApiClient(process.env.BACKEND_URL ?? 'http://localhost:8080', {
    cache: 'no-store',
  });
  const { data } = await client.POST('/api/v1/admin/auth/refresh', { body: { refreshToken } });
  return data ?? null;
});

// Pièces d'identité : affichées par URL signée de 5 minutes, servies par le stockage (ADR 0012).
const STORAGE_ORIGIN = storageOrigin({
  S3_PUBLIC_ENDPOINT: process.env.S3_PUBLIC_ENDPOINT,
  S3_ENDPOINT: process.env.S3_ENDPOINT,
});

function contentSecurityPolicy(nonce: string): string {
  const isDev = process.env.NODE_ENV === 'development';
  // style-src 'unsafe-inline' : les composants (Base UI, Recharts) posent des attributs style,
  // qu'un nonce ne couvre pas. Les scripts, eux, exigent le nonce.
  return [
    "default-src 'self'",
    `script-src 'self' 'nonce-${nonce}' 'strict-dynamic'${isDev ? " 'unsafe-eval'" : ''}`,
    "style-src 'self' 'unsafe-inline'",
    `img-src 'self' data:${STORAGE_ORIGIN ? ` ${STORAGE_ORIGIN}` : ''}`,
    "font-src 'self'",
    "connect-src 'self'",
    "object-src 'none'",
    "base-uri 'self'",
    "form-action 'self'",
    "frame-ancestors 'none'",
    ...(isDev ? [] : ['upgrade-insecure-requests']),
  ].join('; ');
}

function isPublic(pathname: string): boolean {
  return PUBLIC_PATHS.some((path) => pathname === path || pathname.startsWith(`${path}/`));
}

/**
 * Proxy du back-office : CSP avec nonce, accès réservé aux sessions admin, rafraîchissement des
 * jetons avant expiration (une seule fois par refresh token, voir `createRefreshDeduplicator`).
 */
export async function proxy(request: NextRequest) {
  const nonce = Buffer.from(crypto.randomUUID()).toString('base64');
  const csp = contentSecurityPolicy(nonce);
  const { pathname, search } = request.nextUrl;

  const withHeaders = (response: NextResponse) => {
    response.headers.set('Content-Security-Policy', csp);
    return response;
  };
  const toLogin = () => {
    const url = new URL('/login', request.url);
    if (pathname !== '/') url.searchParams.set('next', pathname + search);
    const response = NextResponse.redirect(url);
    response.cookies.delete(ACCESS_COOKIE);
    response.cookies.delete(REFRESH_COOKIE);
    return withHeaders(response);
  };

  let refreshed: TokenPair | null = null;
  if (!isPublic(pathname)) {
    const accessToken = request.cookies.get(ACCESS_COOKIE)?.value;
    const refreshToken = request.cookies.get(REFRESH_COOKIE)?.value;
    if (needsRefresh(accessToken, Date.now())) {
      if (!refreshToken) return toLogin();
      refreshed = await refreshOnce(refreshToken);
      if (!refreshed?.accessToken) return toLogin();
      // Les composants serveur de cette requête lisent déjà le nouveau jeton.
      request.cookies.set(ACCESS_COOKIE, refreshed.accessToken);
      request.cookies.set(REFRESH_COOKIE, refreshed.refreshToken ?? '');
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
