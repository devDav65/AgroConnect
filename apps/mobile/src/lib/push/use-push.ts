import { useQueryClient } from '@tanstack/react-query';
import * as Notifications from 'expo-notifications';
import { router } from 'expo-router';
import { useEffect } from 'react';
import { useTranslation } from 'react-i18next';
import { notificationsKey } from '@/lib/messaging';
import { pushHref, pushSupported, registerToken, syncPushRegistration } from './push';

function open(response: Notifications.NotificationResponse | null) {
  const href = pushHref(response?.notification.request.content.data);
  if (href) router.push(href);
}

/**
 * Espace connecté : réenregistre l'appareil au démarrage, suit la rotation du jeton, ouvre l'écran
 * d'un push touché (application fermée ou non) et rafraîchit les notifications in-app à réception.
 */
export function usePushNotifications() {
  const { t } = useTranslation();
  const queryClient = useQueryClient();
  const channelName = t('push.channelName');

  useEffect(() => {
    if (!pushSupported()) return;
    // Application ouverte : le push s'affiche aussi (bannière, sans son ni pastille).
    Notifications.setNotificationHandler({
      handleNotification: async () => ({
        shouldShowBanner: true,
        shouldShowList: true,
        shouldPlaySound: false,
        shouldSetBadge: false,
      }),
    });
    void syncPushRegistration(channelName);

    const tokenSubscription = Notifications.addPushTokenListener((token) => {
      if (typeof token.data === 'string' && token.data) void registerToken(token.data);
    });
    const received = Notifications.addNotificationReceivedListener(() => {
      void queryClient.invalidateQueries({ queryKey: notificationsKey });
    });
    const tapped = Notifications.addNotificationResponseReceivedListener(open);

    // Application lancée par l'appui sur un push.
    void Notifications.getLastNotificationResponseAsync().then((response) => {
      if (!response) return;
      open(response);
      void Notifications.clearLastNotificationResponseAsync();
    });

    return () => {
      tokenSubscription.remove();
      received.remove();
      tapped.remove();
    };
  }, [channelName, queryClient]);
}
