import { formatDateLome, formatQuantity, formatXof, type Problem } from '@agriconnect/shared';
import { useQueryClient } from '@tanstack/react-query';
import { Stack, router, useLocalSearchParams } from 'expo-router';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Alert, StyleSheet, View } from 'react-native';
import { api, call } from '@/api/client';
import { useIsOffline } from '@/components/network-banner';
import { ProblemBanner } from '@/components/problem-banner';
import { Banner, Button, Card, ErrorState, LoadingState, Screen, Text } from '@/components/ui';
import { problemOf } from '@/lib/account';
import { catalogLabels, useCatalog } from '@/lib/catalog';
import { listingQueryKey, myListingsQueryKey, useListing, type Listing } from '@/lib/listings';
import { usePrefsStore } from '@/lib/prefs-store';
import { useProblemMessage } from '@/lib/problem-message';
import { colors, spacing } from '@/theme/tokens';

type Action = 'pause' | 'resume' | 'close' | 'delete';

/** Gestion d'une de mes annonces : actions en ligne seulement (jamais confirmées localement). */
export default function MyListingScreen() {
  const { id } = useLocalSearchParams<{ id: string }>();
  const { t } = useTranslation();
  const message = useProblemMessage();
  const offline = useIsOffline();
  const queryClient = useQueryClient();
  const language = usePrefsStore((s) => s.language);
  const labels = catalogLabels(useCatalog().data, language);
  const listing = useListing(id);
  const [running, setRunning] = useState<Action | null>(null);
  const [problem, setProblem] = useState<Problem | null>(null);

  async function refreshLists() {
    await queryClient.invalidateQueries({ queryKey: myListingsQueryKey });
    await queryClient.invalidateQueries({ queryKey: ['listings', 'search'] });
  }

  async function run(action: Action) {
    setRunning(action);
    setProblem(null);
    const path = { params: { path: { id } } };
    const result = await call<unknown>(() => {
      switch (action) {
        case 'pause':
          return api.POST('/api/v1/listings/{id}/pause', path);
        case 'resume':
          return api.POST('/api/v1/listings/{id}/resume', path);
        case 'close':
          return api.POST('/api/v1/listings/{id}/close', path);
        case 'delete':
          return api.DELETE('/api/v1/listings/{id}', path);
      }
    });
    setRunning(null);
    if (!result.ok) {
      setProblem(result.problem);
      return;
    }
    await refreshLists();
    if (action === 'delete') {
      queryClient.removeQueries({ queryKey: listingQueryKey(id) });
      router.back();
      return;
    }
    queryClient.setQueryData(listingQueryKey(id), result.data as Listing);
  }

  function confirm(action: 'close' | 'delete') {
    Alert.alert(t(`myListing.${action}Title`), t(`myListing.${action}Message`), [
      { text: t('common.cancel'), style: 'cancel' },
      { text: t(`myListing.${action}`), style: 'destructive', onPress: () => void run(action) },
    ]);
  }

  if (listing.isPending) {
    return (
      <Screen>
        <LoadingState label={t('common.loading')} />
      </Screen>
    );
  }
  if (listing.isError && !listing.data) {
    return (
      <Screen>
        <ErrorState
          title={t('listing.loadError')}
          message={message(problemOf(listing.error))}
          action={{ label: t('common.retry'), onPress: () => void listing.refetch() }}
        />
      </Screen>
    );
  }

  const data = listing.data;
  const status = data.status ?? 'PUBLISHED';
  const unit = labels.unit(data.unitCode);
  const editable = status === 'PUBLISHED' || status === 'PAUSED';
  const disabledHint = offline ? t('common.offlineDisabled') : undefined;

  return (
    <Screen>
      <Stack.Screen options={{ title: labels.product(data.productCode) }} />
      {offline ? <Banner tone="offline" message={t('myListing.offline')} /> : null}
      <Card>
        <Text variant="small" color={colors.textMuted}>
          {t('myListing.status')}
        </Text>
        <Text variant="heading">{t(`myListing.statuses.${status}`)}</Text>
        {status === 'REMOVED' ? (
          <>
            <Text>{t('trust.listingRemovedOwner')}</Text>
            {data.removalReason ? (
              <Text variant="bodyStrong">
                {t('trust.removalReason', { reason: data.removalReason })}
              </Text>
            ) : null}
          </>
        ) : null}
        {data.expiresAt && editable ? (
          <Text variant="small" color={colors.textMuted}>
            {t('myListing.expiresAt', { date: formatDateLome(data.expiresAt) })}
          </Text>
        ) : null}
      </Card>
      <Card>
        <Text variant="bodyStrong">{labels.product(data.productCode)}</Text>
        <Text>{`${formatQuantity(data.quantity ?? '0')} × ${unit}`}</Text>
        <Text color={colors.primary} variant="bodyStrong">
          {t('listing.pricePerUnit', { price: formatXof(data.priceXof ?? 0), unit })}
        </Text>
        <Text variant="small" color={colors.textMuted}>
          {[data.locality, labels.region(data.regionCode)].filter(Boolean).join(', ')}
        </Text>
      </Card>
      <ProblemBanner problem={problem} />
      <View style={styles.actions}>
        {editable ? (
          <Button
            label={t('myListing.edit')}
            disabled={offline || running !== null}
            accessibilityHint={disabledHint}
            onPress={() => router.push({ pathname: '/my-listings/edit', params: { id } })}
          />
        ) : null}
        {status === 'PUBLISHED' ? (
          <Button
            variant="secondary"
            label={t('myListing.pause')}
            loading={running === 'pause'}
            disabled={offline || running !== null}
            accessibilityHint={disabledHint}
            onPress={() => void run('pause')}
          />
        ) : null}
        {status === 'PAUSED' ? (
          <Button
            variant="secondary"
            label={t('myListing.resume')}
            loading={running === 'resume'}
            disabled={offline || running !== null}
            accessibilityHint={disabledHint}
            onPress={() => void run('resume')}
          />
        ) : null}
        {editable ? (
          <Button
            variant="secondary"
            label={t('myListing.close')}
            loading={running === 'close'}
            disabled={offline || running !== null}
            accessibilityHint={disabledHint}
            onPress={() => confirm('close')}
          />
        ) : null}
        <Button
          variant="text"
          label={t('myListing.delete')}
          loading={running === 'delete'}
          disabled={offline || running !== null}
          accessibilityHint={disabledHint}
          onPress={() => confirm('delete')}
        />
      </View>
    </Screen>
  );
}

const styles = StyleSheet.create({
  actions: { gap: spacing.sm },
});
