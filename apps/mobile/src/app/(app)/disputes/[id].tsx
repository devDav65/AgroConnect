import { formatDateTimeLome } from '@agriconnect/shared';
import { router, useLocalSearchParams } from 'expo-router';
import { useTranslation } from 'react-i18next';
import { useIsOffline } from '@/components/network-banner';
import { Banner, Button, Card, ErrorState, LoadingState, Screen, Text } from '@/components/ui';
import { problemOf } from '@/lib/account';
import { useDispute } from '@/lib/moderation';
import { useProblemMessage } from '@/lib/problem-message';
import { colors } from '@/theme/tokens';

/** Litige : statut, description, parties et conclusion du support (médiation seulement). */
export default function DisputeScreen() {
  const { id, created } = useLocalSearchParams<{ id: string; created?: string }>();
  const { t } = useTranslation();
  const message = useProblemMessage();
  const offline = useIsOffline();
  const dispute = useDispute(id);

  if (dispute.isPending) {
    return (
      <Screen>
        <LoadingState label={t('common.loading')} />
      </Screen>
    );
  }
  if (dispute.isError && !dispute.data) {
    return (
      <Screen>
        <ErrorState
          title={t('dispute.loadError')}
          message={message(problemOf(dispute.error))}
          action={{ label: t('common.retry'), onPress: () => void dispute.refetch() }}
        />
      </Screen>
    );
  }

  const data = dispute.data;
  const status = data.status ?? 'OPEN';
  return (
    <Screen>
      {created ? <Banner tone="success" message={t('dispute.created')} /> : null}
      {offline ? <Banner tone="offline" message={t('dispute.cachedOffline')} /> : null}
      <Card>
        <Text variant="small" color={colors.textMuted}>
          {t('dispute.statusLabel')}
        </Text>
        <Text variant="heading">{t(`dispute.statuses.${status}`)}</Text>
        <Text color={colors.textMuted}>{t(`dispute.statusHints.${status}`)}</Text>
      </Card>
      <Card>
        <Text variant="small" color={colors.textMuted}>
          {data.mine
            ? t('dispute.openedByYou', { date: formatDateTimeLome(data.createdAt ?? '') })
            : t('dispute.openedBy', {
                name: data.openedBy?.displayName ?? '',
                date: formatDateTimeLome(data.createdAt ?? ''),
              })}
        </Text>
        <Text variant="bodyStrong">{t('dispute.description')}</Text>
        <Text>{data.description}</Text>
      </Card>
      {data.conclusion ? (
        <Card>
          <Text variant="bodyStrong">{t('dispute.conclusion')}</Text>
          <Text>{data.conclusion}</Text>
          {data.closedAt ? (
            <Text variant="small" color={colors.textMuted}>
              {t('dispute.closedAt', { date: formatDateTimeLome(data.closedAt) })}
            </Text>
          ) : null}
        </Card>
      ) : null}
      <Text variant="small" color={colors.textMuted}>
        {t('dispute.mediation')}
      </Text>
      <Button
        variant="secondary"
        label={t('dispute.viewOrder')}
        onPress={() =>
          router.push({ pathname: '/orders/[id]', params: { id: data.orderId ?? '' } })
        }
      />
    </Screen>
  );
}
