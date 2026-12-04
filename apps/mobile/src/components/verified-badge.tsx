import { MaterialCommunityIcons } from '@expo/vector-icons';
import { useTranslation } from 'react-i18next';
import { StyleSheet, View } from 'react-native';
import { Text } from '@/components/ui';
import { colors, radius, spacing } from '@/theme/tokens';

/** Badge « Vérifié » : icône toujours accompagnée de son libellé (identité vérifiée par l'équipe). */
export function VerifiedBadge() {
  const { t } = useTranslation();
  return (
    <View
      style={styles.badge}
      accessible
      accessibilityLabel={t('trust.verifiedA11y')}
      testID="verified-badge"
    >
      <MaterialCommunityIcons
        name="check-decagram"
        size={16}
        color={colors.primary}
        accessibilityElementsHidden
        importantForAccessibility="no"
      />
      <Text variant="small" color={colors.primary}>
        {t('trust.verified')}
      </Text>
    </View>
  );
}

const styles = StyleSheet.create({
  badge: {
    flexDirection: 'row',
    alignItems: 'center',
    alignSelf: 'flex-start',
    gap: spacing.xs,
    paddingHorizontal: spacing.sm,
    paddingVertical: 2,
    borderRadius: radius.pill,
    backgroundColor: colors.primarySoft,
  },
});
