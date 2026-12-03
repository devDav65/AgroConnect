import type { TradeRole } from '@agriconnect/shared';
import { router, useLocalSearchParams } from 'expo-router';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { StyleSheet, View } from 'react-native';
import { ChipGroup } from '@/components/listing-wizard/step-layout';
import { useIsOffline } from '@/components/network-banner';
import { OrderCard } from '@/components/trade-cards';
import { Banner, Chip, EmptyState, ErrorState, LoadingState, Screen } from '@/components/ui';
import { problemOf, useMe } from '@/lib/account';
import { catalogLabels, useCatalog } from '@/lib/catalog';
import { usePrefsStore } from '@/lib/prefs-store';
import { useProblemMessage } from '@/lib/problem-message';
import { useMyOrders } from '@/lib/trade';
import { spacing } from '@/theme/tokens';

/** Mes commandes : achats (acheteur) ou ventes (vendeur). Consultables hors ligne (cache). */
export default function MyOrdersScreen() {
  const params = useLocalSearchParams<{ side?: string }>();
  const { t } = useTranslation();
  const message = useProblemMessage();
  const offline = useIsOffline();
  const language = usePrefsStore((s) => s.language);
  const labels = catalogLabels(useCatalog().data, language);
  const roles = useMe().data?.roles ?? [];
  const [side, setSide] = useState<TradeRole>(params.side === 'SELLER' ? 'SELLER' : 'BUYER');
  const orders = useMyOrders(side);
  const items = orders.data?.items ?? [];
  const both = roles.includes('BUYER') && roles.includes('PRODUCER');

  return (
    <Screen>
      {offline && orders.data ? (
        <Banner tone="offline" message={t('purchaseRequest.cachedOffline')} />
      ) : null}
      {both ? (
        <ChipGroup label={t('trade.order.side')}>
          <Chip
            label={t('trade.order.purchases')}
            selected={side === 'BUYER'}
            onPress={() => setSide('BUYER')}
          />
          <Chip
            label={t('trade.order.sales')}
            selected={side === 'SELLER'}
            onPress={() => setSide('SELLER')}
          />
        </ChipGroup>
      ) : null}
      {orders.isPending ? <LoadingState label={t('common.loading')} /> : null}
      {orders.isError && !orders.data ? (
        <ErrorState
          title={t('trade.order.loadError')}
          message={message(problemOf(orders.error))}
          action={{ label: t('common.retry'), onPress: () => void orders.refetch() }}
        />
      ) : null}
      {orders.data && items.length === 0 ? (
        <EmptyState
          title={t(side === 'BUYER' ? 'trade.order.purchasesEmpty' : 'trade.order.salesEmpty')}
          message={t('trade.order.emptyHint')}
        />
      ) : null}
      <View style={styles.list}>
        {items.map((order) => (
          <OrderCard
            key={order.id}
            order={order}
            labels={labels}
            onPress={() =>
              router.push({ pathname: '/orders/[id]', params: { id: order.id ?? '' } })
            }
          />
        ))}
      </View>
    </Screen>
  );
}

const styles = StyleSheet.create({ list: { gap: spacing.md } });
