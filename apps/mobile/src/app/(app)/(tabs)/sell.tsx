import { formatDateTimeLome } from '@agriconnect/shared';
import { randomUUID } from 'expo-crypto';
import { router } from 'expo-router';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Alert, StyleSheet, View } from 'react-native';
import {
  Banner,
  Button,
  Card,
  EmptyState,
  ErrorState,
  LoadingState,
  Screen,
  Text,
} from '@/components/ui';
import { NotificationsLink } from '@/components/messaging';
import { ListingCard } from '@/components/listing-card';
import { useIsOffline } from '@/components/network-banner';
import { useMe } from '@/lib/account';
import { catalogLabels, useCatalog } from '@/lib/catalog';
import { newDraft, type DraftStatus, type ListingDraft } from '@/lib/drafts/draft';
import { useDraftActions, useDrafts } from '@/lib/drafts/use-drafts';
import { useMyListings } from '@/lib/listings';
import { useOutboxStore } from '@/lib/outbox/outbox';
import { useSyncNow } from '@/lib/outbox/use-outbox';
import { usePrefsStore } from '@/lib/prefs-store';
import { colors, spacing } from '@/theme/tokens';

const SECTIONS: { status: DraftStatus; title: string }[] = [
  { status: 'needsFix', title: 'sell.needsFix' },
  { status: 'queued', title: 'sell.queued' },
  { status: 'draft', title: 'sell.drafts' },
];

/**
 * Onglet « Vendre » : nouvelle annonce, annonces à corriger, en attente d'envoi, brouillons (sur le
 * téléphone), puis mes annonces publiées (serveur, consultables hors ligne depuis le cache).
 */
export default function SellScreen() {
  const { t } = useTranslation();
  const me = useMe();
  const drafts = useDrafts();
  const actions = useDraftActions();
  const language = usePrefsStore((s) => s.language);
  const labels = catalogLabels(useCatalog().data, language);
  const [creating, setCreating] = useState(false);
  const [createError, setCreateError] = useState(false);
  const offline = useIsOffline();
  const syncing = useOutboxStore((s) => s.syncing);
  const syncNow = useSyncNow();
  const mine = useMyListings();
  const queuedCount = drafts.data?.filter((draft) => draft.status === 'queued').length ?? 0;
  const published = mine.data?.items ?? [];

  async function create() {
    if (!me.data?.id) return;
    setCreating(true);
    setCreateError(false);
    try {
      const draft = await actions.save(
        newDraft({ id: randomUUID(), idempotencyKey: randomUUID(), ownerId: me.data.id }),
      );
      router.push({ pathname: '/listing-draft/[id]', params: { id: draft.id } });
    } catch {
      setCreateError(true);
    } finally {
      setCreating(false);
    }
  }

  return (
    <Screen>
      <Button
        label={t('sell.new')}
        loading={creating}
        disabled={!me.data?.id}
        onPress={() => void create()}
      />
      {createError ? <Banner tone="danger" message={t('wizard.saveError')} /> : null}
      <NotificationsLink />
      <View style={styles.actions}>
        <Button
          variant="secondary"
          label={t('purchaseRequest.received')}
          onPress={() => router.push('/purchase-requests/received')}
        />
        <Button
          variant="secondary"
          label={t('purchaseRequest.needs')}
          onPress={() => router.push('/purchase-requests/needs')}
        />
        <Button
          variant="secondary"
          label={t('trade.mine')}
          onPress={() => router.push('/negotiations')}
        />
        <Button
          variant="secondary"
          label={t('trade.order.salesLink')}
          onPress={() => router.push({ pathname: '/orders', params: { side: 'SELLER' } })}
        />
        <Button
          variant="secondary"
          label={t('messaging.mine')}
          onPress={() => router.push('/conversations')}
        />
      </View>
      {drafts.isPending ? <LoadingState label={t('common.loading')} /> : null}
      {drafts.isError ? (
        <ErrorState
          title={t('sell.loadError')}
          action={{ label: t('common.retry'), onPress: () => void drafts.refetch() }}
        />
      ) : null}
      {queuedCount > 0 ? (
        <Card>
          <Text>{offline ? t('sell.queuedOffline') : t('sell.queuedOnline')}</Text>
          <Button
            variant="secondary"
            label={t('sell.sendNow')}
            loading={syncing}
            disabled={offline}
            accessibilityHint={offline ? t('common.offlineDisabled') : undefined}
            onPress={() => void syncNow()}
          />
        </Card>
      ) : null}
      {drafts.data && drafts.data.length === 0 && published.length === 0 && !mine.isPending ? (
        <EmptyState title={t('sell.empty')} message={t('sell.emptyHint')} />
      ) : null}
      {SECTIONS.map(({ status, title }) => {
        const items = drafts.data?.filter((draft) => draft.status === status) ?? [];
        if (items.length === 0) return null;
        return (
          <View key={status} style={styles.section}>
            <Text variant="heading" accessibilityRole="header">
              {t(title, { count: items.length })}
            </Text>
            {items.map((draft) => (
              <DraftCard
                key={draft.id}
                draft={draft}
                onDelete={() => void actions.remove(draft.id)}
              />
            ))}
          </View>
        );
      })}
      <View style={styles.section}>
        <Text variant="heading" accessibilityRole="header">
          {t('sell.published')}
        </Text>
        {mine.isPending ? <LoadingState label={t('common.loading')} /> : null}
        {mine.isError && !mine.data ? (
          <ErrorState
            title={t('sell.publishedError')}
            action={{ label: t('common.retry'), onPress: () => void mine.refetch() }}
          />
        ) : null}
        {mine.data && published.length === 0 ? (
          <Text color={colors.textMuted}>{t('sell.noPublished')}</Text>
        ) : null}
        {published.map((listing) => (
          <ListingCard
            key={listing.id}
            listing={listing}
            labels={labels}
            footer={t(`myListing.statuses.${listing.status ?? 'PUBLISHED'}`)}
            onPress={() =>
              router.push({ pathname: '/my-listings/[id]', params: { id: listing.id ?? '' } })
            }
          />
        ))}
      </View>
    </Screen>
  );
}

function DraftCard({ draft, onDelete }: { draft: ListingDraft; onDelete: () => void }) {
  const { t } = useTranslation();
  const language = usePrefsStore((s) => s.language);
  const labels = catalogLabels(useCatalog().data, language);
  const title = draft.productCode ? labels.product(draft.productCode) : t('sell.untitled');

  function confirmDelete() {
    Alert.alert(t('sell.deleteTitle'), t('sell.deleteMessage', { title }), [
      { text: t('common.cancel'), style: 'cancel' },
      { text: t('sell.delete'), style: 'destructive', onPress: onDelete },
    ]);
  }

  return (
    <Card>
      <Text variant="bodyStrong">{title}</Text>
      <Text variant="small" color={colors.textMuted}>
        {t('sell.updatedAt', { date: formatDateTimeLome(draft.updatedAt) })}
      </Text>
      {draft.status === 'needsFix' ? (
        <Banner tone="warning" message={t('wizard.needsFix')} />
      ) : null}
      {draft.status === 'queued' ? (
        <Text variant="small" color={colors.secondary}>
          {t('sell.waitingNetwork')}
        </Text>
      ) : null}
      <View style={styles.actions}>
        {draft.status !== 'queued' ? (
          <Button
            variant="secondary"
            label={t('sell.resume')}
            onPress={() =>
              router.push({ pathname: '/listing-draft/[id]', params: { id: draft.id } })
            }
          />
        ) : null}
        <Button variant="text" label={t('sell.delete')} onPress={confirmDelete} />
      </View>
    </Card>
  );
}

const styles = StyleSheet.create({
  section: { gap: spacing.md },
  actions: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.sm },
});
