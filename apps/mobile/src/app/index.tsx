import { router } from 'expo-router';
import { useTranslation } from 'react-i18next';
import { ScrollView, StyleSheet, Text } from 'react-native';
import { PrimaryButton } from '@/components/primary-button';

export default function HomeScreen() {
  const { t } = useTranslation();
  return (
    <ScrollView contentContainerStyle={styles.container}>
      <Text accessibilityRole="header" style={styles.heading}>
        {t('home.heading')}
      </Text>
      <Text style={styles.tagline}>{t('home.tagline')}</Text>
      <PrimaryButton label={t('home.statusButton')} onPress={() => router.push('/status')} />
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  container: { flexGrow: 1, justifyContent: 'center', gap: 16, padding: 24 },
  heading: { fontSize: 28, fontWeight: '700', color: '#1B1B1B' },
  tagline: { fontSize: 18, color: '#424242' },
});
