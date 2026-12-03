import { MaterialCommunityIcons } from '@expo/vector-icons';
import { router } from 'expo-router';
import { useTranslation } from 'react-i18next';
import { StyleSheet, View } from 'react-native';
import { Button, Screen, Text } from '@/components/ui';
import { useFlowStore } from '@/flows/flow-store';
import { colors, spacing } from '@/theme/tokens';

export default function WelcomeScreen() {
  const { t } = useTranslation();
  return (
    <Screen>
      <View style={styles.hero}>
        <MaterialCommunityIcons
          name="sprout"
          size={72}
          color={colors.primary}
          accessibilityElementsHidden
        />
        <Text variant="title" accessibilityRole="header" style={styles.center}>
          {t('common.appName')}
        </Text>
        <Text color={colors.textMuted} style={styles.center}>
          {t('welcome.intro')}
        </Text>
      </View>
      <View style={styles.actions}>
        <Button label={t('welcome.login')} onPress={() => router.push('/login')} />
        <Button
          variant="secondary"
          label={t('welcome.register')}
          onPress={() => {
            useFlowStore.getState().reset();
            router.push('/register/roles');
          }}
        />
        <Button
          variant="text"
          label={t('welcome.changeLanguage')}
          onPress={() => router.push('/change-language')}
        />
        <Button
          variant="text"
          label={t('welcome.serverStatus')}
          onPress={() => router.push('/status')}
        />
      </View>
    </Screen>
  );
}

const styles = StyleSheet.create({
  hero: { flex: 1, alignItems: 'center', justifyContent: 'center', gap: spacing.md },
  center: { textAlign: 'center' },
  actions: { gap: spacing.md },
});
