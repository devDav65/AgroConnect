import { formatDateTimeLome } from '@agriconnect/shared';
import { useQueryClient } from '@tanstack/react-query';
import { router } from 'expo-router';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Pressable, StyleSheet, View } from 'react-native';
import { api, call } from '@/api/client';
import { useNotificationText } from '@/components/messaging';
import { useIsOffline } from '@/components/network-banner';
import {
  Banner,
  Button,
  EmptyState,
  ErrorState,
  LoadingState,
  Screen,
  Text,
} from '@/components/ui';
import { problemOf } from '@/lib/account';
import { catalogLabels, useCatalog } from '@/lib/catalog';
import {
  notificationsKey,
  useNotifications,
  useScreenActive,
  type AppNotification,
} from '@/lib/messaging';
import { notificationHref } from '@/lib/notification-target';
import { usePrefsStore } from '@/lib/prefs-store';
import { useProblemMessage } from '@/lib/problem-message';
import { colors, radius, spacing } from '@/theme/tokens';

/** Notifications in-app : un appui ouvre l'écran concerné et marque la notification lue. */
export default function NotificationsScreen() {
  const { t } = useTranslation();
  const message = useProblemMessage();
  const offline = useIsOffline();
  const queryClient = useQueryClient();
  const language = usePrefsStore((s) => s.language);
  const labels = catalogLabels(useCatalog().data, language);
  const textOf = useNotificationText(labels);
  const notifications = useNotifications(useScreenActive());
  const [busy, setBusy] = useState(false);
  const items = notifications.data?.items ?? [];
  const anyUnread = items.some((n) => !n.read);

  async function readAll() {
    setBusy(true);
    await call(() => api.POST('/api/v1/me/notifications/read-all'));
    setBusy(false);
    await queryClient.invalidateQueries({ queryKey: notificationsKey });
  }

  function open(notification: AppNotification) {
    if (!notification.read && notification.id) {
      const id = notification.id;
      void call(() =>
        api.POST('/api/v1/me/notifications/{id}/read', { params: { path: { id } } }),
      ).then(() => queryClient.invalidateQueries({ queryKey: notificationsKey }));
    }
    const href = notificationHref(notification);
    if (href) router.push(href);
  }

  return (
    <Screen>
      {offline && notifications.data ? (
        <Banner tone="offline" message={t('notifications.cachedOffline')} />
      ) : null}
      {notifications.isPending ? <LoadingState label={t('common.loading')} /> : null}
      {notifications.isError && !notifications.data ? (
        <ErrorState
          title={t('notifications.loadError')}
          message={message(problemOf(notifications.error))}
          action={{ label: t('common.retry'), onPress: () => void notifications.refetch() }}
        />
      ) : null}
      {notifications.data && items.length === 0 ? (
        <EmptyState title={t('notifications.empty')} message={t('notifications.emptyHint')} />
      ) : null}
      {anyUnread ? (
        <Button
          variant="secondary"
          label={t('notifications.readAll')}
          loading={busy}
          disabled={offline}
          accessibilityHint={offline ? t('common.offlineDisabled') : undefined}
          onPress={() => void readAll()}
        />
      ) : null}
      <View style={styles.list}>
        {items.map((notification) => {
          const text = textOf(notification);
          const date = formatDateTimeLome(notification.updatedAt ?? notification.createdAt ?? '');
          const unread = !notification.read;
          return (
            <Pressable
              key={notification.id}
              accessibilityRole="button"
              accessibilityLabel={[unread ? t('notifications.unread') : '', text, date]
                .filter(Boolean)
                .join('. ')}
              onPress={() => open(notification)}
              style={({ pressed }) => [
                styles.item,
                unread && styles.unread,
                pressed && styles.pressed,
              ]}
            >
              {unread ? (
                <Text variant="small" color={colors.primary}>
                  {t('notifications.unread')}
                </Text>
              ) : null}
              <Text variant={unread ? 'bodyStrong' : 'body'}>{text}</Text>
              <Text variant="small" color={colors.textMuted}>
                {date}
              </Text>
            </Pressable>
          );
        })}
      </View>
    </Screen>
  );
}

const styles = StyleSheet.create({
  list: { gap: spacing.md },
  item: {
    gap: spacing.xs,
    padding: spacing.md,
    borderRadius: radius.lg,
    backgroundColor: colors.surface,
    borderWidth: 1,
    borderColor: colors.divider,
    minHeight: 48,
  },
  unread: { borderColor: colors.primary, backgroundColor: colors.primarySoft },
  pressed: { opacity: 0.85 },
});
