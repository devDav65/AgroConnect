import { SUPPORTED_LOCALES, ACTIVE_LOCALES, type SupportedLocale } from '@agriconnect/shared';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';
import { usePrefsStore } from '@/lib/prefs-store';
import { spacing } from '@/theme/tokens';
import { CheckboxCard } from './checkbox-card';
import { StepHeader } from './step-header';
import { Button, Screen } from './ui';

/** Choix de la langue : français actif ; éwé et kabiyè annoncés, sans traduction inventée. */
export function LanguagePicker({ onDone }: { onDone?: () => void }) {
  const { t } = useTranslation();
  const current = usePrefsStore((s) => s.language);
  const choose = usePrefsStore((s) => s.choose);
  const [selected, setSelected] = useState<SupportedLocale>(current ?? 'fr');
  return (
    <Screen>
      <StepHeader heading={t('language.heading')} intro={t('language.intro')} />
      <View style={{ gap: spacing.md }} accessibilityRole="radiogroup">
        {SUPPORTED_LOCALES.map((locale) => {
          const active = ACTIVE_LOCALES.includes(locale);
          return (
            <CheckboxCard
              key={locale}
              kind="radio"
              label={t(`language.${locale}`)}
              checked={selected === locale}
              disabled={!active}
              badge={active ? undefined : t('language.soon')}
              onToggle={() => setSelected(locale)}
            />
          );
        })}
      </View>
      <Button
        label={t('common.continue')}
        onPress={() => {
          void choose(selected).then(onDone);
        }}
      />
    </Screen>
  );
}
