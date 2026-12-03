/** Destination après connexion : uniquement une page interne de l'espace compte. */
export function safeNext(next: unknown): string {
  return typeof next === 'string' &&
    next.startsWith('/account') &&
    !next.startsWith('//') &&
    !next.includes('\\')
    ? next
    : '/account';
}
