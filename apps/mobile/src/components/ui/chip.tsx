import { Pressable, StyleSheet } from 'react-native';
import { colors, radius, spacing, touchTarget } from '@/theme/tokens';
import { Text } from './text';

/** Choix compact (filtre, catégorie) : zone tactile ≥ 48 dp, état sélectionné annoncé. */
export function Chip({
  label,
  selected = false,
  onPress,
  disabled = false,
}: {
  label: string;
  selected?: boolean;
  onPress: () => void;
  disabled?: boolean;
}) {
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityState={{ selected, disabled }}
      disabled={disabled}
      onPress={onPress}
      style={({ pressed }) => [
        styles.chip,
        selected && styles.selected,
        pressed && styles.pressed,
        disabled && styles.disabled,
      ]}
    >
      <Text variant="bodyStrong" color={selected ? colors.onPrimary : colors.primary}>
        {label}
      </Text>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  chip: {
    minHeight: touchTarget,
    justifyContent: 'center',
    paddingHorizontal: spacing.lg,
    borderRadius: radius.pill,
    borderWidth: 1,
    borderColor: colors.primary,
    backgroundColor: colors.surface,
  },
  selected: { backgroundColor: colors.primary },
  pressed: { opacity: 0.8 },
  disabled: { opacity: 0.5 },
});
