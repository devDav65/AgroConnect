import { MaterialCommunityIcons } from '@expo/vector-icons';
import type { ComponentProps } from 'react';
import { ActivityIndicator, StyleSheet, View } from 'react-native';
import { colors, spacing } from '@/theme/tokens';
import { Button } from './button';
import { Text } from './text';

type IconName = ComponentProps<typeof MaterialCommunityIcons>['name'];

function State({
  icon,
  iconColor,
  title,
  message,
  action,
}: {
  icon: IconName;
  iconColor: string;
  title: string;
  message?: string;
  action?: { label: string; onPress: () => void };
}) {
  return (
    <View style={styles.container} accessibilityLiveRegion="polite">
      <MaterialCommunityIcons name={icon} size={48} color={iconColor} accessibilityElementsHidden />
      <Text variant="heading" style={styles.center} accessibilityRole="header">
        {title}
      </Text>
      {message ? (
        <Text color={colors.textMuted} style={styles.center}>
          {message}
        </Text>
      ) : null}
      {action ? <Button label={action.label} onPress={action.onPress} variant="secondary" /> : null}
    </View>
  );
}

export function EmptyState(props: {
  title: string;
  message?: string;
  action?: { label: string; onPress: () => void };
}) {
  return <State icon="sprout-outline" iconColor={colors.secondary} {...props} />;
}

export function ErrorState(props: {
  title: string;
  message?: string;
  action?: { label: string; onPress: () => void };
}) {
  return <State icon="alert-circle-outline" iconColor={colors.danger} {...props} />;
}

export function LoadingState({ label }: { label: string }) {
  return (
    <View style={styles.container} accessibilityRole="progressbar" accessibilityLabel={label}>
      <ActivityIndicator size="large" color={colors.primary} />
      <Text color={colors.textMuted}>{label}</Text>
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    alignItems: 'center',
    justifyContent: 'center',
    gap: spacing.md,
    padding: spacing.xl,
  },
  center: { textAlign: 'center' },
});
