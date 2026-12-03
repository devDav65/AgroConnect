import { router, useLocalSearchParams } from 'expo-router';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { StyleSheet, View } from 'react-native';
import { ChipGroup } from '@/components/listing-wizard/step-layout';
import { useIsOffline } from '@/components/network-banner';
import { NegotiationCard } from '@/components/trade-cards';
import { Banner, Chip, EmptyState, ErrorState, LoadingState, Screen, Text } from '@/components/ui';
import { problemOf } from '@/lib/account';
import { catalogLabels, useCatalog } from '@/lib/catalog';
import { usePrefsStore } from '@/lib/prefs-store';
import { useProblemMessage } from '@/lib/problem-message';
import { useMyNegotiations, type NegotiationStatus } from '@/lib/trade';
import { colors, spacing } from '@/theme/tokens';

const STATUSES: NegotiationStatus[] = ['OPEN', 'AGREED', 'BROKEN', 'EXPIRED'];

/**
 * Mes négociations (acheteur ou vendeur), filtrables par statut ; ou les propositions reçues
 * sur un besoin (`purchaseRequestId`). Consultables hors ligne depuis le cache.
 */
export default function MyNegotiationsScreen() {
  const { purchaseRequestId } = useLocalSearchParams<{ purchaseRequestId?: string }>();
  const { t } = useTranslation();
  const message = useProblemMessage();
  const offline = useIsOffline();
  const language = usePrefsStore((s) => s.language);
  const labels = catalogLabels(useCatalog().data, language);
  const [status, setStatus] = useState<NegotiationStatus | undefined>(
    purchaseRequestId ? undefined : 'OPEN',
  );
  const negotiations = useMyNegotiations({ status, purchaseRequestId });
  const items = negotiations.data?.items ?? [];

  return (
    <Screen>
      {offline && negotiations.data ? (
        <Banner tone="offline" message={t('purchaseRequest.cachedOffline')} />
      ) : null}
      {purchaseRequestId ? <Text color={colors.textMuted}>{t('trade.proposalsHint')}</Text> : null}
      <ChipGroup label={t('trade.filterStatus')}>
        <Chip
          label={t('filters.all')}
          selected={status === undefined}
          onPress={() => setStatus(undefined)}
        />
        {STATUSES.map((value) => (
          <Chip
            key={value}
            label={t(`trade.negotiationStatuses.${value}`)}
            selected={status === value}
            onPress={() => setStatus(value)}
          />
        ))}
      </ChipGroup>
      {negotiations.isPending ? <LoadingState label={t('common.loading')} /> : null}
      {negotiations.isError && !negotiations.data ? (
        <ErrorState
          title={t('trade.loadError')}
          message={message(problemOf(negotiations.error))}
          action={{ label: t('common.retry'), onPress: () => void negotiations.refetch() }}
        />
      ) : null}
      {negotiations.data && items.length === 0 ? (
        <EmptyState
          title={t('trade.negotiationsEmpty')}
          message={t('trade.negotiationsEmptyHint')}
        />
      ) : null}
      <View style={styles.list}>
        {items.map((negotiation) => (
          <NegotiationCard
            key={negotiation.id}
            negotiation={negotiation}
            labels={labels}
            onPress={() =>
              router.push({ pathname: '/negotiations/[id]', params: { id: negotiation.id ?? '' } })
            }
          />
        ))}
      </View>
    </Screen>
  );
}

const styles = StyleSheet.create({ list: { gap: spacing.md } });
