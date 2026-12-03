/**
 * Lecture de l'expiration d'un JWT, sans vérification de signature : le BFF ne s'en sert que
 * pour décider quand rafraîchir. Le backend vérifie chaque jeton à chaque requête.
 */
export function jwtExpiresAt(token: string): number | null {
  const payload = token.split('.')[1];
  if (!payload) return null;
  try {
    const json = JSON.parse(Buffer.from(payload, 'base64url').toString('utf8')) as {
      exp?: unknown;
    };
    return typeof json.exp === 'number' ? json.exp * 1000 : null;
  } catch {
    return null;
  }
}

/** Jeton absent, illisible ou qui expire dans moins de `marginMs`. */
export function needsRefresh(token: string | undefined, now: number, marginMs = 30_000): boolean {
  if (!token) return true;
  const expiresAt = jwtExpiresAt(token);
  return expiresAt === null || expiresAt - marginMs <= now;
}
