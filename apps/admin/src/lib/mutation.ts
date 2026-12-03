import 'server-only';
import { revalidatePath } from 'next/cache';
import { z } from 'zod';
import { problemCode } from './admin-session';
import type { ActionResult } from './schemas';

export const uuidSchema = z.uuid();

/**
 * Exécute une écriture sur le backend depuis une action serveur : 401 → connexion, autre erreur
 * → code métier traduit par le client, succès → la page `path` est recalculée.
 */
export async function mutate<T>(
  call: () => Promise<{ data?: T; error?: unknown; response: Response }>,
  path: string,
): Promise<ActionResult<T | null>> {
  const { data, error, response } = await call();
  if (!response.ok) return { ok: false, code: problemCode(response, error) };
  revalidatePath(path);
  return { ok: true, data: data ?? null };
}
