import { ActivityIndicator, Pressable, StyleSheet, View } from 'react-native';
import { colors, radius, spacing, touchTarget } from '@/theme/tokens';
import { Text } from './text';

type Props = {
  label: string;
  onPress: () => void;
  variant?: 'primary' | 'secondary' | 'text';
  disabled?: boolean;
  loading?: boolean;
  /** Explication lue par le lecteur d'écran (ex. pourquoi le bouton est désactivé). */
  accessibilityHint?: string;
  testID?: string;
};

/** Bouton : zone tactile ≥ 48 dp, libellé texte toujours visible, état de chargement. */
export function Button({
  label,
  onPress,
  variant = 'primary',
  disabled = false,
  loading = false,
  accessibilityHint,
  testID,
}: Props) {
  const inactive = disabled || loading;
  const textColor =
    variant === 'primary' ? colors.onPrimary : inactive ? colors.disabled : colors.primary;
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={label}
      accessibilityHint={accessibilityHint}
      accessibilityState={{ disabled: inactive, busy: loading }}
      disabled={inactive}
      onPress={onPress}
      testID={testID}
      style={({ pressed }) => [
        styles.base,
        variant === 'primary' && styles.primary,
        variant === 'primary' && pressed && styles.primaryPressed,
        variant === 'secondary' && styles.secondary,
        variant === 'text' && styles.text,
        pressed && variant !== 'primary' && styles.softPressed,
        inactive && variant === 'primary' && styles.primaryDisabled,
        inactive && variant === 'secondary' && styles.secondaryDisabled,
      ]}
    >
      <View style={styles.row}>
        {loading ? <ActivityIndicator color={textColor} /> : null}
        <Text variant="bodyStrong" color={textColor} style={styles.label}>
          {label}
        </Text>
      </View>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  base: {
    minHeight: touchTarget,
    paddingHorizontal: spacing.xl,
    paddingVertical: spacing.md,
    borderRadius: radius.md,
    alignItems: 'center',
    justifyContent: 'center',
  },
  row: { flexDirection: 'row', alignItems: 'center', gap: spacing.sm },
  label: { textAlign: 'center' },
  primary: { backgroundColor: colors.primary },
  primaryPressed: { backgroundColor: colors.primaryPressed },
  primaryDisabled: { backgroundColor: colors.disabled },
  secondary: { borderWidth: 2, borderColor: colors.primary, backgroundColor: colors.surface },
  secondaryDisabled: { borderColor: colors.disabled },
  text: { backgroundColor: 'transparent', paddingHorizontal: spacing.md },
  softPressed: { backgroundColor: colors.primarySoft },
});
