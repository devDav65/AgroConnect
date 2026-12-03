import { ACTIVE_LOCALES, type SupportedLocale } from '@agriconnect/shared';
import { create } from 'zustand';
import i18n from '@/i18n';
import { secureValues } from '@/auth/secure-storage';

type PrefsState = {
  /** `undefined` : pas encore lu ; `null` : jamais choisie (premier lancement). */
  language: SupportedLocale | null | undefined;
  load: () => Promise<void>;
  choose: (language: SupportedLocale) => Promise<void>;
};

function isActive(value: string | null): value is SupportedLocale {
  return value !== null && (ACTIVE_LOCALES as readonly string[]).includes(value);
}

/**
 * Langue de l'interface, choisie au premier lancement. Gardée dans le stockage sécurisé (seul
 * stockage persistant installé ; une seule petite valeur).
 */
export const usePrefsStore = create<PrefsState>((set) => ({
  language: undefined,
  load: async () => {
    const stored = await secureValues.getLanguage().catch(() => null);
    const language = isActive(stored) ? stored : null;
    if (language) await i18n.changeLanguage(language);
    set({ language });
  },
  choose: async (language) => {
    await secureValues.setLanguage(language).catch(() => undefined);
    await i18n.changeLanguage(language);
    set({ language });
  },
}));
