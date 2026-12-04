import {
  cancelOrderSchema,
  formatDateLome,
  formatDateTimeLome,
  formatQuantity,
  formatXof,
  ORDER_CANCEL_REASON_MAX_LENGTH,
  orderActions,
  type OrderAction,
  type Problem,
} from '@agriconnect/shared';
import { useQueryClient } from '@tanstack/react-query';
import { router, useLocalSearchParams } from 'expo-router';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Alert, StyleSheet, View } from 'react-native';
import { call } from '@/api/client';
import { useIsOffline } from '@/components/network-banner';
import { OrderDispute, OrderRating } from '@/components/order-trust';
import { PartyCard } from '@/components/party-card';
import { ProblemBanner } from '@/components/problem-banner';
import {
  Banner,
  Button,
  Card,
  ErrorState,
  LoadingState,
  Screen,
  Text,
  TextField,
} from '@/components/ui';
import { problemOf } from '@/lib/account';
import { catalogLabels, useCatalog } from '@/lib/catalog';
import { usePrefsStore } from '@/lib/prefs-store';
import { useFieldError, useProblemMessage } from '@/lib/problem-message';
import {
  orderAction,
  orderQueryKey,
  orderState,
  tradeKey,
  useOrder,
  type Order,
} from '@/lib/trade';
import { colors, spacing } from '@/theme/tokens';

const STALE = new Set(['CONFLICT', 'ORDER_STATUS_CONFLICT']);

/**
 * Commande : prix convenu, étapes, historique, et les seules actions possibles pour le lecteur
 * (livraison, réception, paiement déclaré puis confirmé, annulation avec motif). Le paiement se
 * fait hors de l'application ; l'état affiché est toujours celui du serveur.
 */
export default function OrderScreen() {
  const { id, created } = useLocalSearchParams<{ id: string; created?: string }>();
  const { t } = useTranslation();
  const message = useProblemMessage();
  const fieldError = useFieldError();
  const offline = useIsOffline();
  const queryClient = useQueryClient();
  const language = usePrefsStore((s) => s.language);
  const labels = catalogLabels(useCatalog().data, language);
  const order = useOrder(id);
  const [busy, setBusy] = useState<OrderAction | null>(null);
  const [problem, setProblem] = useState<Problem | null>(null);
  const [cancelling, setCancelling] = useState(false);
  const [reason, setReason] = useState('');
  const [reasonError, setReasonError] = useState<string | undefined>();

  if (order.isPending) {
    return (
      <Screen>
        <LoadingState label={t('common.loading')} />
      </Screen>
    );
  }
  if (order.isError && !order.data) {
    return (
      <Screen>
        <ErrorState
          title={t('trade.order.loadError')}
          message={message(problemOf(order.error))}
          action={{ label: t('common.retry'), onPress: () => void order.refetch() }}
        />
      </Screen>
    );
  }

  const data = order.data;
  const role = data.viewerRole ?? 'BUYER';
  const unit = labels.unit(data.unitCode);
  const actions = orderActions(orderState(data), role);
  const other = role === 'BUYER' ? data.seller : data.buyer;

  async function run(action: OrderAction, cancelReason = '') {
    setBusy(action);
    setProblem(null);
    const result = await call(() => orderAction(id, action, data.version ?? 0, cancelReason));
    setBusy(null);
    if (!result.ok) {
      setProblem(result.problem);
      if (STALE.has(result.problem.code)) void order.refetch();
      return;
    }
    queryClient.setQueryData(orderQueryKey(id), result.data as Order);
    setCancelling(false);
    await queryClient.invalidateQueries({ queryKey: tradeKey });
  }

  function confirm(action: OrderAction) {
    if (action === 'cancel') {
      setProblem(null);
      setCancelling(true);
      return;
    }
    Alert.alert(
      t(`trade.order.confirm.${action}.title`),
      t(`trade.order.confirm.${action}.message`),
      [
        { text: t('common.back'), style: 'cancel' },
        { text: t(`trade.order.actions.${action}`), onPress: () => void run(action) },
      ],
    );
  }

  function sendCancel() {
    const parsed = cancelOrderSchema.safeParse({ reason });
    if (!parsed.success) {
      setReasonError(fieldError(parsed.error.issues[0]?.message));
      return;
    }
    setReasonError(undefined);
    void run('cancel', parsed.data.reason);
  }

  const disabledHint = offline ? t('common.offlineDisabled') : undefined;
  return (
    <Screen>
      {created ? <Banner tone="success" message={t('trade.order.created')} /> : null}
      {offline ? <Banner tone="offline" message={t('trade.offline')} /> : null}
      <Card>
        <Text variant="title">{labels.product(data.productCode)}</Text>
        <Text variant="bodyStrong" color={colors.primary}>
          {t(`trade.orderStatuses.${data.status ?? 'CONFIRMED'}`)}
        </Text>
        <Text variant="small" color={colors.textMuted}>
          {t(`trade.order.hints.${role}.${data.status ?? 'CONFIRMED'}`, { defaultValue: '' })}
        </Text>
      </Card>
      <Card>
        <Text>{`${formatQuantity(data.quantity ?? '0')} × ${unit}`}</Text>
        <Text>
          {t('trade.order.agreedPrice', { price: formatXof(data.unitPriceXof ?? 0), unit })}
        </Text>
        <Text variant="heading">
          {t('trade.offerTotal', { total: formatXof(data.totalXof ?? 0) })}
        </Text>
        {data.deliveryDate ? (
          <Text>{t('trade.deliveryOn', { date: formatDateLome(data.deliveryDate) })}</Text>
        ) : null}
      </Card>
      <PartyCard title={t(`trade.roles.${role === 'BUYER' ? 'SELLER' : 'BUYER'}`)} party={other} />
      <Card>
        <Text variant="bodyStrong">
          {t('trade.order.payment', {
            status: t(`trade.paymentStatuses.${data.paymentStatus ?? 'NONE'}`),
          })}
        </Text>
        <Text variant="small" color={colors.textMuted}>
          {t('trade.order.paymentNote')}
        </Text>
      </Card>
      {data.status === 'CANCELLED' ? (
        <Card>
          <Text variant="bodyStrong">
            {t('trade.order.cancelledBy', {
              by:
                data.cancelledBy === role
                  ? t('trade.you')
                  : t(`trade.roles.${data.cancelledBy ?? 'BUYER'}`),
            })}
          </Text>
          {data.cancelReason ? <Text>« {data.cancelReason} »</Text> : null}
        </Card>
      ) : null}
      <OrderRating order={data} />
      <Card>
        <Text variant="bodyStrong">{t('trade.order.history')}</Text>
        {(data.history ?? []).map((step) => (
          <Text key={`${step.event}-${step.at}`} variant="small">
            {t(`trade.order.events.${step.event ?? 'CONFIRMED'}`)} ·{' '}
            {step.by === role ? t('trade.you') : t(`trade.roles.${step.by ?? 'BUYER'}`)} ·{' '}
            {formatDateTimeLome(step.at ?? '')}
          </Text>
        ))}
      </Card>
      <ProblemBanner problem={problem} />
      {cancelling ? (
        <Card>
          <TextField
            label={t('trade.order.cancelReason')}
            hint={t('trade.order.cancelReasonHint')}
            value={reason}
            onChangeText={setReason}
            error={reasonError}
            multiline
            maxLength={ORDER_CANCEL_REASON_MAX_LENGTH}
          />
          <Button
            variant="secondary"
            label={t('trade.order.actions.cancel')}
            loading={busy === 'cancel'}
            disabled={offline || busy !== null}
            accessibilityHint={disabledHint}
            onPress={sendCancel}
          />
          <Button variant="text" label={t('common.back')} onPress={() => setCancelling(false)} />
        </Card>
      ) : (
        <View style={styles.actions}>
          {actions.map((action) => (
            <Button
              key={action}
              variant={action === 'cancel' ? 'text' : 'primary'}
              label={t(`trade.order.actions.${action}`)}
              loading={busy === action}
              disabled={offline || busy !== null}
              accessibilityHint={disabledHint}
              onPress={() => confirm(action)}
            />
          ))}
        </View>
      )}
      <OrderDispute order={data} />
      <Button
        variant="text"
        label={t('trade.order.viewNegotiation')}
        onPress={() =>
          router.push({ pathname: '/negotiations/[id]', params: { id: data.negotiationId ?? '' } })
        }
      />
    </Screen>
  );
}

const styles = StyleSheet.create({ actions: { gap: spacing.md } });
