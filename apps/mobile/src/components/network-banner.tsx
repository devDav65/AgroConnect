import { useNetworkState } from 'expo-network';
import { useTranslation } from 'react-i18next';
import { StyleSheet, View } from 'react-native';
import { spacing } from '@/theme/tokens';
import { Banner } from './ui';

/** Hook partagé : `true` seulement quand le téléphone est certainement hors ligne. */
export function useIsOffline(): boolean {
  return useNetworkState().isConnected === false;
}

/** Bandeau global affiché tant que le téléphone n'a pas de réseau. */
export function NetworkBanner() {
  const { t } = useTranslation();
  if (!useIsOffline()) return null;
  return (
    <View style={styles.wrapper}>
      <Banner
        tone="offline"
        title={t('network.offlineTitle')}
        message={t('network.offlineMessage')}
        testID="network-banner"
      />
    </View>
  );
}

const styles = StyleSheet.create({
  wrapper: { paddingHorizontal: spacing.lg, paddingTop: spacing.sm },
});
