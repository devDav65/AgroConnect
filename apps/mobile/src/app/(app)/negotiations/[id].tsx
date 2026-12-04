import {
  formatDateLome,
  formatDateTimeLome,
  formatQuantity,
  formatXof,
  type Problem,
} from '@agriconnect/shared';
import { useQueryClient } from '@tanstack/react-query';
import { randomUUID } from 'expo-crypto';
import { router, useLocalSearchParams } from 'expo-router';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Alert, StyleSheet, View } from 'react-native';
import { api, call } from '@/api/client';
import { ContactButton } from '@/components/messaging';
import { useIsOffline } from '@/components/network-banner';
import { OfferForm } from '@/components/offer-form';
import { ProblemBanner } from '@/components/problem-banner';
import { Banner, Button, Card, ErrorState, LoadingState, Screen, Text } from '@/components/ui';
import { problemOf } from '@/lib/account';
import { catalogLabels, useCatalog } from '@/lib/catalog';
import { usePrefsStore } from '@/lib/prefs-store';
import { useProblemMessage } from '@/lib/problem-message';
import {
  negotiationQueryKey,
  toOfferInput,
  tradeKey,
  useNegotiation,
  type Negotiation,
  type Offer,
  type OfferFields,
} from '@/lib/trade';
import { colors, radius, spacing } from '@/theme/tokens';

/** Statuts qui signalent un changement d'état côté serveur : on recharge la négociation. */
const STALE = new Set([
  'CONFLICT',
  'NEGOTIATION_STATUS_CONFLICT',
  'NEGOTIATION_NOT_YOUR_TURN',
  'NEGOTIATION_OFFER_OUTDATED',
]);

/**
 * Négociation : fil des offres, et pour la partie dont c'est le tour « Accepter » (crée la
 * commande) ou « Contre-proposer » ; « Rompre » pour les deux. En ligne seulement.
 */
export default function NegotiationScreen() {
  const { id, sent } = useLocalSearchParams<{ id: string; sent?: string }>();
  const { t } = useTranslation();
  const message = useProblemMessage();
  const offline = useIsOffline();
  const queryClient = useQueryClient();
  const language = usePrefsStore((s) => s.language);
  const labels = catalogLabels(useCatalog().data, language);
  const negotiation = useNegotiation(id);
  const [busy, setBusy] = useState<'accept' | 'break' | 'counter' | null>(null);
  const [problem, setProblem] = useState<Problem | null>(null);
  // Une clé par contre-offre : renouvelée après chaque envoi réussi.
  const [counterKey, setCounterKey] = useState<string | null>(null);

  if (negotiation.isPending) {
    return (
      <Screen>
        <LoadingState label={t('common.loading')} />
      </Screen>
    );
  }
  if (negotiation.isError && !negotiation.data) {
    return (
      <Screen>
        <ErrorState
          title={t('trade.loadError')}
          message={message(problemOf(negotiation.error))}
          action={{ label: t('common.retry'), onPress: () => void negotiation.refetch() }}
        />
      </Screen>
    );
  }

  const data = negotiation.data;
  const unit = labels.unit(data.unitCode);
  const open = data.status === 'OPEN';
  const canAnswer = open && data.yourTurn === true;
  const other = data.viewerRole === 'BUYER' ? data.seller : data.buyer;

  async function settle(result: Awaited<ReturnType<typeof call<Negotiation>>>) {
    if (!result.ok) {
      setProblem(result.problem);
      if (STALE.has(result.problem.code)) void negotiation.refetch();
      return false;
    }
    queryClient.setQueryData(negotiationQueryKey(id), result.data);
    await queryClient.invalidateQueries({ queryKey: tradeKey });
    return true;
  }

  async function counter(offer: OfferFields) {
    if (!counterKey) return;
    setBusy('counter');
    setProblem(null);
    const result = await call(() =>
      api.POST('/api/v1/negotiations/{id}/offers', {
        params: { path: { id }, header: { 'Idempotency-Key': counterKey } },
        body: { offer, version: data.version ?? 0 },
      }),
    );
    setBusy(null);
    if (await settle(result)) setCounterKey(null);
  }

  async function breakOff() {
    setBusy('break');
    setProblem(null);
    const result = await call(() =>
      api.POST('/api/v1/negotiations/{id}/break', {
        params: { path: { id } },
        body: { version: data.version ?? 0 },
      }),
    );
    setBusy(null);
    await settle(result);
  }

  async function accept() {
    const offerId = data.lastOffer?.id;
    if (!offerId) return;
    setBusy('accept');
    setProblem(null);
    const result = await call(() =>
      api.POST('/api/v1/negotiations/{id}/accept', {
        params: { path: { id } },
        body: { offerId, version: data.version ?? 0 },
      }),
    );
    setBusy(null);
    if (!result.ok) {
      setProblem(result.problem);
      // Peut-être déjà conclue par un essai dont la réponse s'est perdue : on recharge.
      if (STALE.has(result.problem.code)) void negotiation.refetch();
      return;
    }
    await queryClient.invalidateQueries({ queryKey: tradeKey });
    router.replace({
      pathname: '/orders/[id]',
      params: { id: result.data.id ?? '', created: '1' },
    });
  }

  function confirmAccept() {
    const offer = data.lastOffer;
    Alert.alert(
      t('trade.confirm.accept.title'),
      t('trade.confirm.accept.message', {
        quantity: formatQuantity(offer?.quantity ?? '0'),
        unit,
        total: formatXof(offer?.totalXof ?? 0),
      }),
      [
        { text: t('common.back'), style: 'cancel' },
        { text: t('trade.actions.accept'), onPress: () => void accept() },
      ],
    );
  }

  function confirmBreak() {
    Alert.alert(t('trade.confirm.break.title'), t('trade.confirm.break.message'), [
      { text: t('common.back'), style: 'cancel' },
      { text: t('trade.actions.break'), style: 'destructive', onPress: () => void breakOff() },
    ]);
  }

  const disabledHint = offline ? t('common.offlineDisabled') : undefined;
  return (
    <Screen>
      {sent ? <Banner tone="success" message={t('trade.offerSent')} /> : null}
      {offline ? <Banner tone="offline" message={t('trade.offline')} /> : null}
      <Card>
        <Text variant="title">{labels.product(data.productCode)}</Text>
        <Text variant="bodyStrong" color={canAnswer ? colors.primary : colors.textMuted}>
          {open
            ? t(data.yourTurn ? 'trade.yourTurn' : 'trade.theirTurn')
            : t(`trade.negotiationStatuses.${data.status ?? 'OPEN'}`)}
        </Text>
        {other?.displayName ? (
          <Text variant="small" color={colors.textMuted}>
            {t(data.viewerRole === 'BUYER' ? 'trade.withSeller' : 'trade.withBuyer', {
              name: other.displayName,
            })}
          </Text>
        ) : null}
        {open ? (
          <Text variant="small" color={colors.textMuted}>
            {t('trade.expiresAt', { date: formatDateLome(data.expiresAt ?? '') })}
          </Text>
        ) : null}
      </Card>
      <View style={styles.thread} accessibilityRole="list">
        {(data.offers ?? []).map((offer) => (
          <OfferBubble
            key={offer.id}
            offer={offer}
            mine={offer.author === data.viewerRole}
            unit={unit}
          />
        ))}
      </View>
      {data.status === 'AGREED' && data.orderId ? (
        <Button
          label={t('trade.viewOrder')}
          onPress={() =>
            router.push({ pathname: '/orders/[id]', params: { id: data.orderId ?? '' } })
          }
        />
      ) : null}
      <ProblemBanner problem={counterKey ? null : problem} />
      {counterKey ? (
        <Card>
          <Text variant="heading">{t('trade.counterTitle')}</Text>
          <OfferForm
            unitLabel={unit}
            defaults={toOfferInput(data.lastOffer)}
            submitLabel={t('trade.sendCounter')}
            sending={busy === 'counter'}
            disabled={offline}
            disabledHint={disabledHint}
            problem={problem}
            onSubmit={(offer) => void counter(offer)}
            onCancel={() => {
              setCounterKey(null);
              setProblem(null);
            }}
          />
        </Card>
      ) : (
        <View style={styles.actions}>
          {canAnswer ? (
            <>
              <Button
                label={t('trade.actions.accept')}
                loading={busy === 'accept'}
                disabled={offline || busy !== null}
                accessibilityHint={disabledHint}
                onPress={confirmAccept}
              />
              <Button
                variant="secondary"
                label={t('trade.actions.counter')}
                disabled={offline || busy !== null}
                accessibilityHint={disabledHint}
                onPress={() => {
                  setProblem(null);
                  setCounterKey(randomUUID());
                }}
              />
            </>
          ) : null}
          {open ? (
            <Button
              variant="text"
              label={t('trade.actions.break')}
              loading={busy === 'break'}
              disabled={offline || busy !== null}
              accessibilityHint={disabledHint}
              onPress={confirmBreak}
            />
          ) : null}
        </View>
      )}
      {data.purchaseRequestId && data.seller?.id ? (
        <ContactButton
          purchaseRequestId={data.purchaseRequestId}
          sellerId={data.seller.id}
          name={other?.displayName}
        />
      ) : null}
      <Button
        variant="text"
        label={t('trade.viewRequest')}
        onPress={() =>
          router.push({
            pathname: '/purchase-requests/[id]',
            params: { id: data.purchaseRequestId ?? '' },
          })
        }
      />
    </Screen>
  );
}

function OfferBubble({ offer, mine, unit }: { offer: Offer; mine: boolean; unit: string }) {
  const { t } = useTranslation();
  const lines = [
    t('trade.offerLine', {
      quantity: formatQuantity(offer.quantity ?? '0'),
      unit,
      price: formatXof(offer.unitPriceXof ?? 0),
    }),
    t('trade.offerTotal', { total: formatXof(offer.totalXof ?? 0) }),
    offer.deliveryDate ? t('trade.deliveryOn', { date: formatDateLome(offer.deliveryDate) }) : null,
  ].filter((line): line is string => line !== null);
  const author = mine ? t('trade.you') : t(`trade.roles.${offer.author ?? 'BUYER'}`);
  return (
    <View
      style={[styles.bubble, mine ? styles.mine : styles.theirs]}
      accessible
      accessibilityLabel={[author, ...lines, offer.note ?? ''].join('. ')}
    >
      <Text variant="small" color={colors.textMuted}>
        {author} · {formatDateTimeLome(offer.createdAt ?? '')}
      </Text>
      {lines.map((line, index) => (
        <Text key={line} variant={index === 0 ? 'bodyStrong' : 'body'}>
          {line}
        </Text>
      ))}
      {offer.note ? <Text color={colors.textMuted}>« {offer.note} »</Text> : null}
    </View>
  );
}

const styles = StyleSheet.create({
  thread: { gap: spacing.sm },
  bubble: {
    gap: spacing.xs,
    padding: spacing.md,
    borderRadius: radius.lg,
    borderWidth: 1,
    maxWidth: '92%',
  },
  mine: { alignSelf: 'flex-end', backgroundColor: colors.successSoft, borderColor: colors.border },
  theirs: { alignSelf: 'flex-start', backgroundColor: colors.surface, borderColor: colors.border },
  actions: { gap: spacing.md },
});
