import { MaterialCommunityIcons } from '@expo/vector-icons';
import type { ComponentProps } from 'react';
import { Pressable, StyleSheet, View } from 'react-native';
import { colors, radius, spacing, touchTarget } from '@/theme/tokens';
import { Text } from './ui';

type Props = {
  label: string;
  description?: string;
  icon?: ComponentProps<typeof MaterialCommunityIcons>['name'];
  checked: boolean;
  onToggle: () => void;
  disabled?: boolean;
  /** Choix unique (langue) ou multiple (rôles, CGU). */
  kind?: 'checkbox' | 'radio';
  badge?: string;
};

/** Carte à cocher : toute la carte est la zone tactile, libellé et explication visibles. */
export function CheckboxCard({
  label,
  description,
  icon,
  checked,
  onToggle,
  disabled = false,
  kind = 'checkbox',
  badge,
}: Props) {
  const mark =
    kind === 'radio'
      ? checked
        ? 'radiobox-marked'
        : 'radiobox-blank'
      : checked
        ? 'checkbox-marked'
        : 'checkbox-blank-outline';
  return (
    <Pressable
      accessibilityRole={kind}
      accessibilityState={{ checked, disabled }}
      accessibilityLabel={[label, description, badge].filter(Boolean).join('. ')}
      disabled={disabled}
      onPress={onToggle}
      style={({ pressed }) => [
        styles.card,
        checked && styles.checked,
        pressed && styles.pressed,
        disabled && styles.disabled,
      ]}
    >
      {icon ? (
        <MaterialCommunityIcons
          name={icon}
          size={32}
          color={disabled ? colors.disabled : colors.secondary}
          accessibilityElementsHidden
        />
      ) : null}
      <View style={styles.texts}>
        <Text variant="bodyStrong" color={disabled ? colors.textMuted : colors.text}>
          {label}
        </Text>
        {description ? (
          <Text variant="small" color={colors.textMuted}>
            {description}
          </Text>
        ) : null}
        {badge ? (
          <Text variant="small" color={colors.warningText}>
            {badge}
          </Text>
        ) : null}
      </View>
      <MaterialCommunityIcons
        name={mark}
        size={28}
        color={disabled ? colors.disabled : checked ? colors.primary : colors.textMuted}
        accessibilityElementsHidden
      />
    </Pressable>
  );
}

const styles = StyleSheet.create({
  card: {
    minHeight: touchTarget + 16,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.md,
    padding: spacing.lg,
    borderWidth: 2,
    borderColor: colors.border,
    borderRadius: radius.lg,
    backgroundColor: colors.surface,
  },
  checked: { borderColor: colors.primary, backgroundColor: colors.primarySoft },
  pressed: { opacity: 0.85 },
  disabled: { borderColor: colors.divider, backgroundColor: colors.background },
  texts: { flex: 1, gap: 2 },
});
