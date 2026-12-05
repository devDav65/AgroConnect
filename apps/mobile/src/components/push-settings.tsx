import { useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Linking } from 'react-native';
import { useIsOffline } from '@/components/network-banner';
import { Banner, Button, Card, Text } from '@/components/ui';
import { disablePush, enablePush, pushStatus, type PushStatus } from '@/lib/push/push';
import { colors } from '@/theme/tokens';

/**
 * Réglage « Notifications push » (ADR 0013) : explication avant toute demande d'autorisation
 * (jamais au premier lancement), activation, coupure, renvoi aux réglages si refusées.
 */
export function PushSettings() {
  const { t } = useTranslation();
  const offline = useIsOffline();
  const [status, setStatus] = useState<PushStatus | null>(null);
  const [busy, setBusy] = useState(false);
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    let active = true;
    void pushStatus().then((value) => {
      if (active) setStatus(value);
    });
    return () => {
      active = false;
    };
  }, []);

  if (status === null) return null;

  async function change(action: () => Promise<PushStatus>) {
    setFailed(false);
    setBusy(true);
    try {
      setStatus(await action());
    } catch {
      setFailed(true);
    } finally {
      setBusy(false);
    }
  }

  return (
    <Card>
      <Text variant="bodyStrong" accessibilityRole="header">
        {t('push.title')}
      </Text>
      <Text color={colors.textMuted}>{t('push.explain')}</Text>
      <Text variant="small" color={colors.textMuted}>
        {t('push.privacy')}
      </Text>
      <Text variant="bodyStrong">{t(`push.status.${status}`)}</Text>
      {failed ? <Banner tone="warning" message={t('push.failed')} /> : null}
      {status === 'off' ? (
        <Button
          label={t('push.enable')}
          loading={busy}
          disabled={offline}
          accessibilityHint={offline ? t('common.offlineDisabled') : undefined}
          onPress={() => void change(() => enablePush(t('push.channelName')))}
        />
      ) : null}
      {status === 'on' ? (
        <Button
          variant="secondary"
          label={t('push.disable')}
          loading={busy}
          onPress={() =>
            void change(async () => {
              await disablePush();
              return 'off';
            })
          }
        />
      ) : null}
      {status === 'denied' ? (
        <Button
          variant="secondary"
          label={t('push.openSettings')}
          onPress={() => void Linking.openSettings()}
        />
      ) : null}
    </Card>
  );
}
