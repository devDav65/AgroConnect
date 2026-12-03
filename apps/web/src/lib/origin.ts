/**
 * Protection CSRF des route handlers qui modifient l'état : en plus de SameSite=Strict, l'en-tête
 * `Origin` doit être présent et figurer dans la liste blanche `WEB_ALLOWED_ORIGINS` (origines
 * séparées par des virgules ; défaut : http://localhost:3000).
 */
export function allowedOrigins(
  env: string | undefined = process.env.WEB_ALLOWED_ORIGINS,
): string[] {
  const list = (env ?? 'http://localhost:3000')
    .split(',')
    .map((origin) => origin.trim().replace(/\/+$/, ''))
    .filter(Boolean);
  return list;
}

const SAFE_METHODS = new Set(['GET', 'HEAD', 'OPTIONS']);

/** `true` si la requête peut être traitée : méthode sûre, ou `Origin` autorisée. */
export function isOriginAllowed(
  request: { method: string; headers: Headers },
  origins: string[] = allowedOrigins(),
): boolean {
  if (SAFE_METHODS.has(request.method.toUpperCase())) return true;
  const origin = request.headers.get('origin');
  if (!origin || origin === 'null') return false;
  return origins.includes(origin.replace(/\/+$/, ''));
}
