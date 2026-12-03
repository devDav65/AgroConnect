import { ACTIVE_LOCALES, SUPPORTED_LOCALES } from '@agriconnect/shared';
import { useLocale, useTranslations } from 'next-intl';

/**
 * Choix de la langue : français actif ; éwé et kabiyè annoncés mais désactivés (aucune
 * traduction inventée). Deviendra fonctionnel quand les traductions existeront.
 */
export function LanguageSelect() {
  const t = useTranslations('Header');
  const locale = useLocale();
  return (
    <label className="flex items-center gap-2">
      <span className="sr-only">{t('language')}</span>
      <select
        defaultValue={locale}
        aria-label={t('language')}
        className="h-12 rounded-lg border-[1.5px] border-input bg-card px-2 text-base"
      >
        {SUPPORTED_LOCALES.map((code) => (
          <option key={code} value={code} disabled={!ACTIVE_LOCALES.includes(code)}>
            {t(code)}
          </option>
        ))}
      </select>
    </label>
  );
}
