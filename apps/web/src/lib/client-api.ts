import { isProblem, NETWORK_PROBLEM, type Problem } from '@agriconnect/shared';

export type ClientResult<T = null> = { ok: true; data: T } | { ok: false; problem: Problem };

/**
 * Appel d'un route handler du BFF depuis le navigateur. Même origine (cookies httpOnly envoyés
 * automatiquement, en-tête Origin posé par le navigateur). Ne lève jamais.
 */
export async function callBff<T = null>(
  url: string,
  method: 'POST' | 'PATCH' | 'PUT' | 'DELETE',
  body?: unknown,
): Promise<ClientResult<T>> {
  if (typeof navigator !== 'undefined' && navigator.onLine === false) {
    return { ok: false, problem: { code: 'OFFLINE' } };
  }
  try {
    const response = await fetch(url, {
      method,
      credentials: 'same-origin',
      headers: body === undefined ? {} : { 'Content-Type': 'application/json' },
      body: body === undefined ? null : JSON.stringify(body),
    });
    const json: unknown = await response.json().catch(() => null);
    if (json && typeof json === 'object' && 'ok' in json) {
      const result = json as { ok: boolean; data?: T; problem?: unknown };
      if (result.ok) return { ok: true, data: result.data as T };
      if (isProblem(result.problem)) return { ok: false, problem: result.problem };
    }
    return {
      ok: false,
      problem: { code: response.status >= 500 ? 'INTERNAL_ERROR' : 'UNKNOWN' },
    };
  } catch {
    return { ok: false, problem: NETWORK_PROBLEM };
  }
}
