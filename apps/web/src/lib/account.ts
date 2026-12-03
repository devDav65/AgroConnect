import 'server-only';
import type { components } from '@agriconnect/api-client';
import { toProblem, type Problem } from '@agriconnect/shared';
import { cookies, headers } from 'next/headers';
import { redirect } from 'next/navigation';
import { cache } from 'react';
import { backendClient } from './backend';
import { ACCESS_COOKIE } from './session-cookies';

export type Me = components['schemas']['MeResponse'];
export type Session = components['schemas']['SessionResponse'];

/** Client du backend authentifié par le cookie (déjà rafraîchi par le proxy si besoin). */
async function accountApi() {
  const token = (await cookies()).get(ACCESS_COOKIE)?.value;
  if (!token) redirect('/login');
  const h = await headers();
  const forwardedFor = h.get('x-forwarded-for')?.split(',')[0]?.trim();
  const userAgent = h.get('user-agent');
  return backendClient({
    accessToken: token,
    ...(forwardedFor ? { forwardedFor } : {}),
    ...(userAgent ? { userAgent } : {}),
  });
}

export type Loaded<T> = { ok: true; data: T } | { ok: false; problem: Problem };

/** Appel authentifié pour une page du compte ; 401 → reconnexion. */
export async function load<T>(
  request: (api: Awaited<ReturnType<typeof accountApi>>) => Promise<{
    data?: T;
    error?: unknown;
    response: Response;
  }>,
): Promise<Loaded<T>> {
  const api = await accountApi();
  let result: { data?: T; error?: unknown; response: Response };
  try {
    result = await request(api);
  } catch {
    return { ok: false, problem: { code: 'NETWORK' } };
  }
  // Session révoquée entre-temps (autre appareil, changement de mot de passe) : reconnexion.
  if (result.response.status === 401) redirect('/login?expired=1');
  if (!result.response.ok || result.data === undefined) {
    return { ok: false, problem: toProblem(result.response.status, result.error) };
  }
  return { ok: true, data: result.data };
}

/** Compte connecté (une seule requête par rendu). */
export const getMe = cache(() => load((api) => api.GET('/api/v1/me')));

export const getSessions = cache(() => load((api) => api.GET('/api/v1/me/sessions')));
