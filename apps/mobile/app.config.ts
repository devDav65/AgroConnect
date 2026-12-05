import type { ConfigContext, ExpoConfig } from 'expo/config';

/**
 * Complète `app.json` (ADR 0013) : `google-services.json` (projet Firebase) n'est pas versionné ;
 * son chemin vient de `GOOGLE_SERVICES_JSON` (fichier local, ou variable de type fichier d'EAS).
 * Sans lui, l'application fonctionne sans push.
 */
export default ({ config }: ConfigContext): ExpoConfig => {
  const googleServicesFile = process.env.GOOGLE_SERVICES_JSON;
  return {
    ...config,
    name: config.name ?? 'AgriConnect',
    slug: config.slug ?? 'agriconnect',
    android: {
      ...config.android,
      ...(googleServicesFile ? { googleServicesFile } : {}),
    },
  };
};
