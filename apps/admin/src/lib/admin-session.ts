import 'server-only';
import { cookies, headers } from 'next/headers';
import { redirect } from 'next/navigation';
import { cache } from 'react';
import type { components } from '@agriconnect/api-client';
import { backendClient } from './backend';
import { ACCESS_COOKIE } from './session-cookies';

export type AdminMe = components['schemas']['AdminMe'];

/** IP du navigateur transmise au backend (limites de débit, journal d'audit). */
export async function clientIp(): Promise<string | undefined> {
  const forwarded = (await headers()).get('x-forwarded-for');
  return forwarded?.split(',')[0]?.trim() || undefined;
}

/** Client du backend authentifié par le jeton admin du cookie ; sans jeton, retour à la connexion. */
export async function adminApi() {
  const token = (await cookies()).get(ACCESS_COOKIE)?.value;
  if (!token) redirect('/login');
  return backendClient(token, await clientIp());
}

/** Admin connecté (une seule requête par rendu). Session expirée → page de connexion. */
export const getMe = cache(async (): Promise<AdminMe> => {
  const api = await adminApi();
  const { data, response } = await api.GET('/api/v1/admin/me');
  if (response.status === 401 || !data) redirect('/login');
  return data;
});

export async function hasPermission(permission: string): Promise<boolean> {
  return (await getMe()).permissions?.includes(permission) ?? false;
}

/** Réponse du backend en erreur : 401 → connexion ; sinon le code métier (Problem Details). */
export function problemCode(response: Response, error: unknown): string {
  if (response.status === 401) redirect('/login');
  if (error && typeof error === 'object' && 'code' in error && typeof error.code === 'string') {
    return error.code;
  }
  return response.status >= 500 ? 'INTERNAL_ERROR' : 'UNKNOWN';
}
