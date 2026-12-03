import { router } from 'expo-router';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { StyleSheet, View } from 'react-native';
import { ChipGroup } from '@/components/listing-wizard/step-layout';
import { useIsOffline } from '@/components/network-banner';
import { PurchaseRequestCard } from '@/components/purchase-request-card';
import { Banner, Chip, EmptyState, ErrorState, LoadingState, Screen, Text } from '@/components/ui';
import { problemOf } from '@/lib/account';
import { catalogLabels, useCatalog } from '@/lib/catalog';
import { usePrefsStore } from '@/lib/prefs-store';
import { useProblemMessage } from '@/lib/problem-message';
import { useOpenNeeds } from '@/lib/purchase-requests';
import { colors, spacing } from '@/theme/tokens';

/** Besoins ouverts des acheteurs (producteur), filtrables par région de livraison. */
export default function OpenNeedsScreen() {
  const { t } = useTranslation();
  const message = useProblemMessage();
  const offline = useIsOffline();
  const language = usePrefsStore((s) => s.language);
  const catalog = useCatalog();
  const labels = catalogLabels(catalog.data, language);
  const [region, setRegion] = useState<string | null>(null);
  const needs = useOpenNeeds(region);
  const items = needs.data?.items ?? [];

  return (
    <Screen>
      {offline && needs.data ? (
        <Banner tone="offline" message={t('purchaseRequest.cachedOffline')} />
      ) : null}
      <Text color={colors.textMuted}>{t('purchaseRequest.needsHint')}</Text>
      <ChipGroup label={t('purchaseRequest.deliveryRegion')}>
        <Chip label={t('filters.all')} selected={region === null} onPress={() => setRegion(null)} />
        {(catalog.data?.regions ?? []).map((r) => (
          <Chip
            key={r.code}
            label={labels.region(r.code)}
            selected={region === r.code}
            onPress={() => setRegion(r.code ?? null)}
          />
        ))}
      </ChipGroup>
      {needs.isPending ? <LoadingState label={t('common.loading')} /> : null}
      {needs.isError && !needs.data ? (
        <ErrorState
          title={t('purchaseRequest.loadError')}
          message={message(problemOf(needs.error))}
          action={{ label: t('common.retry'), onPress: () => void needs.refetch() }}
        />
      ) : null}
      {needs.data && items.length === 0 ? (
        <EmptyState
          title={t('purchaseRequest.needsEmpty')}
          message={t('purchaseRequest.needsEmptyHint')}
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
