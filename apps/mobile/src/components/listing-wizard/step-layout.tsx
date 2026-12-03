import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { StyleSheet, View } from 'react-native';
import { Button, Text } from '@/components/ui';
import { colors, spacing } from '@/theme/tokens';

export type StepProps<T> = {
  value: T;
  /** Valide l'étape et passe à la suivante avec les valeurs saisies. */
  onNext: (changes: Partial<T>) => void;
  /** Libellé du bouton (« Suivant » par défaut). */
  nextLabel?: string;
  busy?: boolean;
};

/** Titre, contenu et bouton « Suivant » communs aux étapes. */
export function StepLayout({
  title,
  hint,
  children,
  onNext,
  nextLabel,
  nextDisabled,
  busy,
}: {
  title: string;
  hint?: string;
  children: ReactNode;
  onNext: () => void;
  nextLabel?: string;
  nextDisabled?: boolean;
  busy?: boolean;
}) {
  const { t } = useTranslation();
  return (
    <View style={styles.step}>
      <Text variant="heading" accessibilityRole="header">
        {title}
      </Text>
      {hint ? <Text color={colors.textMuted}>{hint}</Text> : null}
      {children}
      <Button
        label={nextLabel ?? t('wizard.next')}
        onPress={onNext}
        disabled={nextDisabled}
        loading={busy}
      />
    </View>
  );
}

export function ChipGroup({ label, children }: { label: string; children: ReactNode }) {
  return (
    <View style={styles.group}>
      <Text variant="bodyStrong">{label}</Text>
      <View style={styles.chips} accessibilityRole="radiogroup" accessibilityLabel={label}>
        {children}
      </View>
    </View>
  );
}

export const stepStyles = StyleSheet.create({
  row: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.sm },
});

const styles = StyleSheet.create({
  step: { gap: spacing.lg },
  group: { gap: spacing.sm },
  chips: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.sm },
});
