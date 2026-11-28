import { createInstance } from 'i18next';
import { initReactI18next } from 'react-i18next';
import fr from './fr.json';

// Français actif. Éwé (ee) et kabiyè (kbp) prévus : sans traduction inventée,
// toute clé absente retombe sur le français (fallbackLng).
export const SUPPORTED_LANGUAGES = ['fr', 'ee', 'kbp'] as const;

const i18n = createInstance();

void i18n.use(initReactI18next).init({
  resources: { fr: { translation: fr } },
  lng: 'fr',
  fallbackLng: 'fr',
  supportedLngs: SUPPORTED_LANGUAGES,
  interpolation: { escapeValue: false }, // React échappe déjà les valeurs
  returnNull: false,
});

export default i18n;
