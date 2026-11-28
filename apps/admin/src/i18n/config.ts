// Langues prévues : français (actif), éwé (ee) et kabiyè (kbp) plus tard.
// Aucune traduction n'est inventée : une clé absente retombe sur le français.
export const locales = ['fr', 'ee', 'kbp'] as const;
export type Locale = (typeof locales)[number];
export const defaultLocale: Locale = 'fr';
