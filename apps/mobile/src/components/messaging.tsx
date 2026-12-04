import { formatDateTimeLome, isKnownNotificationType, type Problem } from '@agriconnect/shared';
import { router } from 'expo-router';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Pressable, StyleSheet, View } from 'react-native';
import { call } from '@/api/client';
import { useIsOffline } from '@/components/network-banner';
import { ProblemBanner } from '@/components/problem-banner';
import { Button, Text } from '@/components/ui';
import type { CatalogLabels } from '@/lib/catalog';
import {
  openConversation,
  useScreenActive,
  useUnreadNotifications,
  type AppNotification,
  type Conversation,
} from '@/lib/messaging';
import { colors, radius, spacing } from '@/theme/tokens';

/** Résumé d'une conversation : autre partie, produit, dernier message, non-lus. */
export function ConversationCard({
  conversation,
  labels,
  onPress,
}: {
  conversation: Conversation;
  labels: CatalogLabels;
  onPress: () => void;
}) {
  const { t } = useTranslation();
  const other = conversation.viewerRole === 'BUYER' ? conversation.seller : conversation.buyer;
  const last = conversation.lastMessage;
  const unread = conversation.unreadCount ?? 0;
  const preview = last
    ? `${last.mine ? `${t('messaging.you')} : ` : ''}${last.deleted ? t('messaging.deleted') : last.hidden ? t('messaging.hidden') : (last.body ?? '')}`
    : t('messaging.noMessages');
  const lines = [
    t('messaging.about', { product: labels.product(conversation.productCode) }),
    preview,
    unread > 0 ? t('messaging.unread', { count: unread }) : null,
  ].filter((line): line is string => line !== null);
  const name = other?.displayName ?? '';
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={[t('messaging.with', { name }), ...lines].join('. ')}
      onPress={onPress}
      style={({ pressed }) => [styles.card, pressed && styles.pressed]}
    >
      <View style={styles.row}>
        <Text variant="bodyStrong" style={styles.grow}>
          {name}
        </Text>
        {unread > 0 ? <Badge count={unread} /> : null}
      </View>
      <Text variant="small" color={colors.textMuted}>
        {lines[0]}
      </Text>
      <Text
        variant={unread > 0 ? 'bodyStrong' : 'small'}
        color={unread > 0 ? colors.text : colors.textMuted}
        numberOfLines={2}
      >
        {preview}
      </Text>
      {conversation.lastMessageAt ? (
        <Text variant="small" color={colors.textMuted}>
          {formatDateTimeLome(conversation.lastMessageAt)}
        </Text>
      ) : null}
    </Pressable>
  );
}

/** Pastille de nombre (décorative : le nombre est aussi dans le libellé accessible). */
export function Badge({ count }: { count: number }) {
  return (
    <View style={styles.badge} accessibilityElementsHidden importantForAccessibility="no">
      <Text variant="small" color={colors.onPrimary}>
        {count > 99 ? '99+' : String(count)}
      </Text>
    </View>
  );
}

/** Texte d'une notification, composé selon son type (le serveur n'envoie aucun texte). */
export function useNotificationText(labels: CatalogLabels) {
  const { t } = useTranslation();
  return (notification: AppNotification) => {
    const values = {
      name: notification.actorName ?? t('notifications.someone'),
      product: notification.productCode
        ? labels.product(notification.productCode)
        : t('notifications.aProduct'),
      count: notification.occurrences ?? 1,
    };
    return isKnownNotificationType(notification.type)
      ? t(`notifications.types.${notification.type}`, values)
      : t('notifications.types.UNKNOWN');
  };
}

/** Entrée « Notifications » avec le nombre de non-lues (rafraîchi toutes les 60 s à l'écran). */
export function NotificationsLink() {
  const { t } = useTranslation();
  const active = useScreenActive();
  const unread = useUnreadNotifications(active).data ?? 0;
  return (
    <Button
      variant="text"
      label={
        unread > 0 ? t('notifications.linkUnread', { count: unread }) : t('notifications.link')
      }
      onPress={() => router.push('/notifications')}
    />
  );
}

/**
 * « Écrire à … » : ouvre (ou retrouve) la conversation de la demande, puis l'affiche. En ligne
 * seulement.
 */
export function ContactButton({
  purchaseRequestId,
  sellerId,
  name,
}: {
  purchaseRequestId: string;
  sellerId?: string;
  name?: string;
}) {
  const { t } = useTranslation();
  const offline = useIsOffline();
  const [busy, setBusy] = useState(false);
  const [problem, setProblem] = useState<Problem | null>(null);

  async function start() {
    setBusy(true);
    setProblem(null);
    const result = await call(() => openConversation(purchaseRequestId, sellerId));
    setBusy(false);
    if (!result.ok) {
      setProblem(result.problem);
      return;
    }
    router.push({ pathname: '/conversations/[id]', params: { id: result.data.id ?? '' } });
  }

  return (
    <View style={styles.contact}>
      <Button
        variant="secondary"
        label={name ? t('messaging.writeTo', { name }) : t('messaging.writeToOther')}
        loading={busy}
        disabled={offline}
        accessibilityHint={offline ? t('common.offlineDisabled') : undefined}
        onPress={() => void start()}
      />
      <ProblemBanner problem={problem} />
    </View>
  );
}

const styles = StyleSheet.create({
  card: {
    gap: spacing.xs,
    padding: spacing.md,
    borderRadius: radius.lg,
    backgroundColor: colors.surface,
    borderWidth: 1,
    borderColor: colors.border,
    minHeight: 48,
  },
  pressed: { opacity: 0.85 },
  row: { flexDirection: 'row', alignItems: 'center', gap: spacing.sm },
  grow: { flexShrink: 1, flexGrow: 1 },
  badge: {
    minWidth: 28,
    paddingHorizontal: spacing.sm,
    paddingVertical: 2,
    borderRadius: radius.pill,
    backgroundColor: colors.primary,
    alignItems: 'center',
  },
  contact: { gap: spacing.sm },
});
