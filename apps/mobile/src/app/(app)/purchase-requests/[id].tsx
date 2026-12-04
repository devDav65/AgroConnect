import { formatDateLome, formatDateTimeLome, type Problem } from '@agriconnect/shared';
import { useQueryClient } from '@tanstack/react-query';
import { router, useLocalSearchParams } from 'expo-router';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Alert, StyleSheet, View } from 'react-native';
import { call } from '@/api/client';
import { ContactButton } from '@/components/messaging';
import { useIsOffline } from '@/components/network-banner';
import { PartyCard } from '@/components/party-card';
import { ProblemBanner } from '@/components/problem-banner';
import { requestLines } from '@/components/purchase-request-card';
import { Banner, Button, Card, ErrorState, LoadingState, Screen, Text } from '@/components/ui';
import { problemOf } from '@/lib/account';
import { catalogLabels, useCatalog } from '@/lib/catalog';
import { usePrefsStore } from '@/lib/prefs-store';
import { useProblemMessage } from '@/lib/problem-message';
import {
  availableActions,
  purchaseRequestQueryKey,
  purchaseRequestsKey,
  respond,
  usePurchaseRequest,
  type PurchaseRequest,
  type PurchaseRequestAction,
} from '@/lib/purchase-requests';
import { useMyNegotiations } from '@/lib/trade';
import { colors, spacing } from '@/theme/tokens';

/**
 * Fiche d'une demande : détail, statut et actions de la partie concernée (accepter, refuser,
 * retirer). En ligne seulement ; le statut affiché est celui renvoyé par le serveur.
 */
export default function PurchaseRequestScreen() {
  const { id, sent } = useLocalSearchParams<{ id: string; sent?: string }>();
  const { t } = useTranslation();
  const message = useProblemMessage();
  const offline = useIsOffline();
  const queryClient = useQueryClient();
  const language = usePrefsStore((s) => s.language);
  const labels = catalogLabels(useCatalog().data, language);
  const request = usePurchaseRequest(id);
  const [busy, setBusy] = useState<PurchaseRequestAction | null>(null);
  const [problem, setProblem] = useState<Problem | null>(null);

  if (request.isPending) {
    return (
      <Screen>
        <LoadingState label={t('common.loading')} />
      </Screen>
    );
  }
  if (request.isError && !request.data) {
    return (
      <Screen>
        <ErrorState
          title={t('purchaseRequest.loadError')}
          message={message(problemOf(request.error))}
          action={{ label: t('common.retry'), onPress: () => void request.refetch() }}
        />
      </Screen>
    );
  }

  const data = request.data;
  const lines = requestLines(data, labels, t);

  async function run(action: PurchaseRequestAction) {
    setBusy(action);
    setProblem(null);
    const result = await call(() => respond(id, action));
    setBusy(null);
    if (!result.ok) {
      setProblem(result.problem);
      // Changée entre-temps (expirée, retirée…) : on affiche son état réel.
      if (result.problem.code === 'PURCHASE_REQUEST_STATUS_CONFLICT') void request.refetch();
      return;
    }
    queryClient.setQueryData(purchaseRequestQueryKey(id), result.data as PurchaseRequest);
    await queryClient.invalidateQueries({ queryKey: purchaseRequestsKey });
  }

  // Retirer un besoin ouvert = le fermer : libellés dédiés.
  const labelOf = (action: PurchaseRequestAction) =>
    action === 'cancel' && data.kind === 'OPEN' ? 'close' : action;

  function confirm(action: PurchaseRequestAction) {
    if (action === 'accept') {
      void run(action);
      return;
    }
    const key = labelOf(action);
    Alert.alert(
      t(`purchaseRequest.confirm.${key}.title`),
      t(`purchaseRequest.confirm.${key}.message`),
      [
        { text: t('common.back'), style: 'cancel' },
        {
          text: t(`purchaseRequest.actions.${key}`),
          style: 'destructive',
          onPress: () => void run(action),
        },
      ],
    );
  }

  const actions = availableActions(data);
  return (
    <Screen>
      {sent ? (
        <Banner
          tone="success"
          message={t(data.kind === 'OPEN' ? 'purchaseRequest.published' : 'purchaseRequest.sent')}
        />
      ) : null}
      {offline ? <Banner tone="offline" message={t('purchaseRequest.offline')} /> : null}
      <Card>
        <Text variant="title">{lines.title}</Text>
        <Text variant="bodyStrong" color={colors.primary}>
          {t(`purchaseRequest.statuses.${data.status ?? 'PENDING'}`)}
        </Text>
        <Text variant="small" color={colors.textMuted}>
          {t(
            `purchaseRequest.statusHints.${data.viewerRole ?? 'BUYER'}.${data.status ?? 'PENDING'}`,
            {
              defaultValue: '',
            },
          )}
        </Text>
      </Card>
      <Card>
        {lines.facts.map((fact) => (
          <Text key={fact}>{fact}</Text>
        ))}
        {data.proposedPriceXof != null ? (
          <Text variant="small" color={colors.textMuted}>
            {t('purchaseRequest.proposedPriceNote')}
          </Text>
        ) : null}
        <Text variant="small" color={colors.textMuted}>
          {t('purchaseRequest.createdAt', { date: formatDateTimeLome(data.createdAt ?? '') })}
        </Text>
        {data.status === 'PENDING' || data.status === 'OPEN' ? (
          <Text variant="small" color={colors.textMuted}>
            {t('purchaseRequest.expiresAt', { date: formatDateLome(data.expiresAt ?? '') })}
          </Text>
        ) : null}
      </Card>
      {data.message ? (
        <Card>
          <Text variant="bodyStrong">{t('purchaseRequest.messageLabel')}</Text>
          <Text>{data.message}</Text>
        </Card>
      ) : null}
      <PartyCard
        title={t(`messaging.roles.${data.viewerRole === 'BUYER' ? 'SELLER' : 'BUYER'}`)}
        party={data.viewerRole === 'BUYER' ? data.seller : data.buyer}
      />
      {data.listingId ? (
        <Button
          variant="secondary"
          label={t('purchaseRequest.viewListing')}
          onPress={() =>
            router.push({ pathname: '/listings/[id]', params: { id: data.listingId ?? '' } })
          }
        />
      ) : null}
      <TradeLinks request={data} />
      {data.kind !== 'OPEN' && data.id ? (
        <ContactButton
          purchaseRequestId={data.id}
          name={(data.viewerRole === 'BUYER' ? data.seller : data.buyer)?.displayName}
        />
      ) : null}
      <ProblemBanner problem={problem} />
      <View style={styles.actions}>
        {actions.map((action) => (
          <Button
            key={action}
            variant={action === 'accept' ? 'primary' : 'secondary'}
            label={t(`purchaseRequest.actions.${labelOf(action)}`)}
            loading={busy === action}
            disabled={offline || (busy !== null && busy !== action)}
            accessibilityHint={offline ? t('common.offlineDisabled') : undefined}
            onPress={() => confirm(action)}
          />
        ))}
      </View>
    </Screen>
  );
}

/**
 * Suite d'une demande : faire une offre (demande acceptée), proposer son produit (besoin, côté
 * producteur), ou voir les propositions reçues (besoin, côté acheteur).
 */
function TradeLinks({ request }: { request: PurchaseRequest }) {
  const { t } = useTranslation();
  const id = request.id ?? '';
  const targeted = request.kind !== 'OPEN';
  const relevant = targeted ? request.status === 'ACCEPTED' : request.status !== undefined;
  const negotiations = useMyNegotiations({ purchaseRequestId: id }, relevant);
  if (!relevant || !negotiations.data) return null;
  const items = negotiations.data.items ?? [];
  const existing = items[0];
  const open = () =>
    router.push({ pathname: '/negotiations/[id]', params: { id: existing?.id ?? '' } });
  const start = () =>
    router.push({ pathname: '/negotiations/new', params: { purchaseRequestId: id } });

  if (!targeted && request.viewerRole === 'BUYER') {
    return items.length > 0 ? (
      <Button
        label={t('trade.viewProposals', { count: items.length })}
        onPress={() =>
          router.push({ pathname: '/negotiations', params: { purchaseRequestId: id } })
        }
      />
    ) : (
      <Text color={colors.textMuted}>{t('trade.noProposals')}</Text>
    );
  }
  if (existing) {
    return <Button label={t('trade.viewNegotiation')} onPress={open} />;
  }
  const canStart = targeted || request.status === 'OPEN';
  return canStart ? (
    <View style={styles.actions}>
      <Text color={colors.textMuted}>
        {t(targeted ? 'trade.makeOfferHint' : 'trade.proposeHint')}
      </Text>
      <Button label={t(targeted ? 'trade.makeOffer' : 'trade.propose')} onPress={start} />
    </View>
  ) : null;
}

const styles = StyleSheet.create({ actions: { gap: spacing.md } });
