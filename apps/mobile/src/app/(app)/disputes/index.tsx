import { formatDateLome } from '@agriconnect/shared';
import { router } from 'expo-router';
import { useTranslation } from 'react-i18next';
import { Pressable, StyleSheet } from 'react-native';
import { useIsOffline } from '@/components/network-banner';
import { Banner, EmptyState, ErrorState, LoadingState, Screen, Text } from '@/components/ui';
import { problemOf } from '@/lib/account';
import { useMyDisputes, type Dispute } from '@/lib/moderation';
import { useProblemMessage } from '@/lib/problem-message';
import { colors, radius, spacing, touchTarget } from '@/theme/tokens';

/** Mes litiges (ouverts par moi ou contre moi), les plus récents d'abord. */
export default function DisputesScreen() {
  const { t } = useTranslation();
  const message = useProblemMessage();
  const offline = useIsOffline();
  const disputes = useMyDisputes();

  if (disputes.isPending) {
    return (
      <Screen>
        <LoadingState label={t('common.loading')} />
      </Screen>
    );
  }
  if (disputes.isError && !disputes.data) {
    return (
      <Screen>
        <ErrorState
          title={t('dispute.listError')}
          message={message(problemOf(disputes.error))}
          action={{ label: t('common.retry'), onPress: () => void disputes.refetch() }}
        />
      </Screen>
    );
  }
  const items = disputes.data.items ?? [];
  return (
    <Screen>
      {offline ? <Banner tone="offline" message={t('dispute.cachedOffline')} /> : null}
      {items.length === 0 ? (
        <EmptyState title={t('dispute.empty')} message={t('dispute.emptyHint')} />
      ) : (
        items.map((dispute) => <DisputeRow key={dispute.id} dispute={dispute} />)
      )}
    </Screen>
  );
}

function DisputeRow({ dispute }: { dispute: Dispute }) {
  const { t } = useTranslation();
  const status = t(`dispute.statuses.${dispute.status ?? 'OPEN'}`);
  const who = dispute.mine
    ? t('dispute.byYou')
    : t('dispute.byOther', { name: dispute.openedBy?.displayName ?? '' });
  const date = formatDateLome(dispute.createdAt ?? '');
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={[status, who, date].join('. ')}
      onPress={() => router.push({ pathname: '/disputes/[id]', params: { id: dispute.id ?? '' } })}
      style={({ pressed }) => [styles.row, pressed && styles.pressed]}
    >
      <Text variant="bodyStrong" color={dispute.status === 'OPEN' ? colors.primary : colors.text}>
        {status}
      </Text>
      <Text variant="small" color={colors.textMuted}>
        {who} · {date}
      </Text>
      <Text numberOfLines={2}>{dispute.description}</Text>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  row: {
    minHeight: touchTarget,
    gap: spacing.xs,
    padding: spacing.lg,
    borderWidth: 1,
    borderColor: colors.border,
    borderRadius: radius.lg,
    backgroundColor: colors.surface,
  },
  pressed: { opacity: 0.85 },
});
