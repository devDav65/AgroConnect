import { useRef, type ComponentRef } from 'react';
import { Pressable, StyleSheet, TextInput, View } from 'react-native';
import { colors, radius, spacing, typography } from '@/theme/tokens';
import { Text } from './text';

type Props = {
  value: string;
  onChange: (value: string) => void;
  label: string;
  error?: string;
  length?: number;
  autoFocus?: boolean;
};

/**
 * Saisie du code reçu par SMS : 6 grandes cases. Un seul champ invisible porte la saisie
 * (clavier numérique, collage, remplissage automatique du SMS) ; les cases ne font qu'afficher.
 */
export function OtpInput({ value, onChange, label, error, length = 6, autoFocus = true }: Props) {
  const input = useRef<ComponentRef<typeof TextInput>>(null);
  const digits = value.padEnd(length, ' ').slice(0, length).split('');
  return (
    <View style={styles.container}>
      <Text variant="bodyStrong">{label}</Text>
      <Pressable
        onPress={() => input.current?.focus()}
        accessible={false}
        style={styles.row}
        importantForAccessibility="no-hide-descendants"
      >
        {digits.map((digit, index) => (
          <View
            key={index}
            style={[
              styles.cell,
              index === Math.min(value.length, length - 1) && styles.active,
              error ? styles.invalid : null,
            ]}
          >
            <Text variant="otp">{digit.trim()}</Text>
          </View>
        ))}
      </Pressable>
      <TextInput
        ref={input}
        value={value}
        onChangeText={(text) => onChange(text.replace(/\D/g, '').slice(0, length))}
        keyboardType="number-pad"
        textContentType="oneTimeCode"
        autoComplete="sms-otp"
        maxLength={length}
        autoFocus={autoFocus}
        accessibilityLabel={label}
        accessibilityHint={error}
        style={styles.hidden}
        caretHidden
      />
      {error ? (
        <Text variant="small" color={colors.danger} accessibilityLiveRegion="polite">
          {error}
        </Text>
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  container: { gap: spacing.sm },
  row: { flexDirection: 'row', justifyContent: 'space-between', gap: spacing.sm },
  cell: {
    flex: 1,
    maxWidth: 56,
    aspectRatio: 0.85,
    minHeight: 56,
    borderWidth: 2,
    borderColor: colors.border,
    borderRadius: radius.md,
    backgroundColor: colors.surface,
    alignItems: 'center',
    justifyContent: 'center',
  },
  active: { borderColor: colors.primary },
  invalid: { borderColor: colors.danger },
  // Champ réel : présent pour le clavier et l'accessibilité, mais visuellement masqué.
  hidden: {
    position: 'absolute',
    opacity: 0.01,
    height: 56,
    width: '100%',
    top: typography.bodyStrong.lineHeight + spacing.sm,
    color: 'transparent',
  },
});
