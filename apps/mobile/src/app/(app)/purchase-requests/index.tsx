import { router } from 'expo-router';
import { useTranslation } from 'react-i18next';
import { StyleSheet, View } from 'react-native';
import { useIsOffline } from '@/components/network-banner';
import { PurchaseRequestCard } from '@/components/purchase-request-card';
import { Banner, Button, EmptyState, ErrorState, LoadingState, Screen } from '@/components/ui';
import { problemOf } from '@/lib/account';
import { catalogLabels, useCatalog } from '@/lib/catalog';
import { usePrefsStore } from '@/lib/prefs-store';
import { useProblemMessage } from '@/lib/problem-message';
import { useSentRequests } from '@/lib/purchase-requests';
import { spacing } from '@/theme/tokens';

/** Mes demandes d'achat et mes besoins publiés (consultables hors ligne depuis le cache). */
export default function MyPurchaseRequestsScreen() {
  const { t } = useTranslation();
  const message = useProblemMessage();
  const offline = useIsOffline();
  const language = usePrefsStore((s) => s.language);
  const labels = catalogLabels(useCatalog().data, language);
  const requests = useSentRequests();
  const items = requests.data?.items ?? [];

  return (
    <Screen>
      {offline && requests.data ? (
        <Banner tone="offline" message={t('purchaseRequest.cachedOffline')} />
      ) : null}
      <Button
        label={t('purchaseRequest.newNeed')}
        onPress={() => router.push('/purchase-requests/new')}
      />
      {requests.isPending ? <LoadingState label={t('common.loading')} /> : null}
      {requests.isError && !requests.data ? (
        <ErrorState
          title={t('purchaseRequest.loadError')}
          message={message(problemOf(requests.error))}
          action={{ label: t('common.retry'), onPress: () => void requests.refetch() }}
        />
      ) : null}
      {requests.data && items.length === 0 ? (
        <EmptyState
          title={t('purchaseRequest.sentEmpty')}
          message={t('purchaseRequest.sentEmptyHint')}
        />
      ) : null}
      <View style={styles.list}>
        {items.map((request) => (
          <PurchaseRequestCard
            key={request.id}
            request={request}
            labels={labels}
            onPress={() =>
              router.push({ pathname: '/purchase-requests/[id]', params: { id: request.id ?? '' } })
            }
          />
        ))}
      </View>
    </Screen>
  );
}

const styles = StyleSheet.create({ list: { gap: spacing.md } });
