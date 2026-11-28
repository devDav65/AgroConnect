import { useTranslation } from 'react-i18next';
import { ActivityIndicator, ScrollView, StyleSheet, Text, View } from 'react-native';
import { PrimaryButton } from '@/components/primary-button';
import { type HealthState, useBackendHealth } from '@/hooks/use-backend-health';

const COLORS: Record<Exclude<HealthState, 'checking'>, { border: string; background: string }> = {
  up: { border: '#2E7D32', background: '#E8F5E9' },
  down: { border: '#B26A00', background: '#FFF8E1' },
  unreachable: { border: '#C62828', background: '#FFEBEE' },
  offline: { border: '#455A64', background: '#ECEFF1' },
};

const HINTS: Partial<Record<HealthState, string>> = {
  unreachable: 'status.unreachableHint',
  offline: 'status.offlineHint',
};

export default function StatusScreen() {
  const { t } = useTranslation();
  const { state, retry, apiUrl } = useBackendHealth();
  const hint = HINTS[state];

  return (
    <ScrollView contentContainerStyle={styles.container}>
      {state === 'checking' ? (
        <View accessibilityRole="progressbar" accessibilityLiveRegion="polite" style={styles.row}>
          <ActivityIndicator size="large" color="#1B5E20" />
          <Text style={styles.message}>{t('status.checking')}</Text>
        </View>
      ) : (
        <View
          accessibilityLiveRegion="polite"
          style={[
            styles.card,
            { borderColor: COLORS[state].border, backgroundColor: COLORS[state].background },
          ]}
        >
          <Text style={styles.message}>{t(`status.${state}`)}</Text>
          {hint ? <Text style={styles.hint}>{t(hint)}</Text> : null}
        </View>
      )}
      <Text style={styles.hint}>{t('status.serverAddress', { url: apiUrl })}</Text>
      <PrimaryButton label={t('status.retry')} onPress={retry} disabled={state === 'checking'} />
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  container: { flexGrow: 1, gap: 16, padding: 24 },
  row: { flexDirection: 'row', alignItems: 'center', gap: 12 },
  card: { borderLeftWidth: 6, borderRadius: 8, padding: 16, gap: 8 },
  message: { fontSize: 18, fontWeight: '600', color: '#1B1B1B' },
  hint: { fontSize: 16, color: '#424242' },
});
