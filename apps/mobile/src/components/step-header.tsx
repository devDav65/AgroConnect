import { useTranslation } from 'react-i18next';
import { View } from 'react-native';
import { colors, spacing } from '@/theme/tokens';
import { Text } from './ui';

/** Titre d'une étape de formulaire, avec sa position (« Étape 2 sur 3 »). */
export function StepHeader({
  heading,
  intro,
  step,
}: {
  heading: string;
  intro?: string;
  step?: { current: number; total: number };
}) {
  const { t } = useTranslation();
  return (
    <View style={{ gap: spacing.xs }}>
      {step ? (
        <Text variant="small" color={colors.secondary}>
          {t('common.stepOf', step)}
        </Text>
      ) : null}
      <Text variant="title" accessibilityRole="header">
        {heading}
      </Text>
      {intro ? <Text color={colors.textMuted}>{intro}</Text> : null}
    </View>
  );
}
