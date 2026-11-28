import 'server-only';
import { connection } from 'next/server';

export type BackendHealth =
  | { state: 'up' | 'down'; status: string; checkedAt: string }
  | { state: 'unreachable'; checkedAt: string };

const TIMEOUT_MS = 3000;

/** Interroge /actuator/health du backend, côté serveur uniquement. */
export async function getBackendHealth(): Promise<BackendHealth> {
  await connection(); // toujours évalué à la requête, jamais prérendu
  const baseUrl = process.env.BACKEND_URL ?? 'http://localhost:8080';
  const checkedAt = new Date().toISOString();
  try {
    const response = await fetch(`${baseUrl}/actuator/health`, {
      cache: 'no-store',
      signal: AbortSignal.timeout(TIMEOUT_MS),
      headers: { Accept: 'application/json' },
    });
    const body: unknown = await response.json().catch(() => null);
    const status =
      typeof body === 'object' &&
      body !== null &&
      'status' in body &&
      typeof body.status === 'string'
        ? body.status
        : 'UNKNOWN';
    return { state: response.ok && status === 'UP' ? 'up' : 'down', status, checkedAt };
  } catch {
    return { state: 'unreachable', checkedAt };
  }
}
