import { MaterialCommunityIcons } from '@expo/vector-icons';
import type { ComponentProps } from 'react';
import { StyleSheet, View } from 'react-native';
import { colors, radius, spacing } from '@/theme/tokens';
import { Text } from './text';

type Tone = 'danger' | 'warning' | 'info' | 'success' | 'offline';

const TONES: Record<
  Tone,
  { fg: string; bg: string; icon: ComponentProps<typeof MaterialCommunityIcons>['name'] }
> = {
  danger: { fg: colors.danger, bg: colors.dangerSoft, icon: 'alert-circle-outline' },
  warning: { fg: colors.warningText, bg: colors.warningSoft, icon: 'alert-outline' },
  info: { fg: colors.secondary, bg: colors.secondarySoft, icon: 'information-outline' },
  success: { fg: colors.success, bg: colors.successSoft, icon: 'check-circle-outline' },
  offline: { fg: colors.offline, bg: colors.offlineSoft, icon: 'wifi-off' },
};

/** Message en bandeau ; l'icône accompagne toujours un texte (jamais seule). */
export function Banner({
  tone,
  title,
  message,
  testID,
}: {
  tone: Tone;
  title?: string;
  message: string;
  testID?: string;
}) {
  const { fg, bg, icon } = TONES[tone];
  return (
    <View
      testID={testID}
      accessibilityRole={tone === 'danger' ? 'alert' : 'summary'}
      accessibilityLiveRegion="polite"
      style={[styles.banner, { backgroundColor: bg, borderLeftColor: fg }]}
    >
      <MaterialCommunityIcons name={icon} size={24} color={fg} accessibilityElementsHidden />
      <View style={styles.texts}>
        {title ? (
          <Text variant="bodyStrong" color={fg}>
            {title}
          </Text>
        ) : null}
        <Text variant="small" color={colors.text}>
          {message}
        </Text>
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  banner: {
    flexDirection: 'row',
    gap: spacing.md,
    padding: spacing.md,
    borderRadius: radius.sm,
    borderLeftWidth: 5,
    alignItems: 'flex-start',
  },
  texts: { flex: 1, gap: 2 },
});
