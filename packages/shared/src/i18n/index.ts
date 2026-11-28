/**
 * Langues de l'interface. Français actif ; éwé (ee) et kabiyè (kbp) prévus, sans traduction
 * inventée : toute clé absente retombe sur le français.
 */
export const SUPPORTED_LOCALES = ['fr', 'ee', 'kbp'] as const;
export type SupportedLocale = (typeof SUPPORTED_LOCALES)[number];
export const DEFAULT_LOCALE: SupportedLocale = 'fr';
export const ACTIVE_LOCALES: readonly SupportedLocale[] = ['fr'];
