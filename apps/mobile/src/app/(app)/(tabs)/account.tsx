import { formatDateLome, formatTgPhone } from '@agriconnect/shared';
import { router, useLocalSearchParams } from 'expo-router';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';
import { logout } from '@/auth/auth-api';
import { NotificationsLink } from '@/components/messaging';
import { PushSettings } from '@/components/push-settings';
import { useIsOffline } from '@/components/network-banner';
import { Banner, Button, Card, ErrorState, LoadingState, Screen, Text } from '@/components/ui';
import { problemOf, useMe } from '@/lib/account';
import { useProblemMessage } from '@/lib/problem-message';
import { colors, spacing } from '@/theme/tokens';

export default function ProfileScreen() {
  const { t } = useTranslation();
  const message = useProblemMessage();
  const offline = useIsOffline();
  const { saved } = useLocalSearchParams<{ saved?: string }>();
  const me = useMe();
  const [loggingOut, setLoggingOut] = useState(false);

  const logoutButton = (
    <Button
      variant="secondary"
      label={t('profile.logout')}
      loading={loggingOut}
      onPress={() => {
        setLoggingOut(true);
        void logout();
      }}
    />
  );

  if (me.isPending) {
    return (
      <Screen>
        <LoadingState label={t('common.loading')} />
      </Screen>
    );
  }

  if (me.isError && !me.data) {
    return (
      <Screen>
        <ErrorState
          title={t('profile.loadError')}
          message={message(problemOf(me.error))}
          action={{ label: t('common.retry'), onPress: () => void me.refetch() }}
        />
        {logoutButton}
      </Screen>
    );
  }

  const user = me.data;
  return (
    <Screen>
      {offline ? <Banner tone="offline" message={t('profile.cachedOffline')} /> : null}
      {saved === 'name' ? <Banner tone="success" message={t('profile.nameSaved')} /> : null}
      {saved === 'password' ? <Banner tone="success" message={t('changePassword.done')} /> : null}
      <Card>
        <Text variant="title" accessibilityRole="header">
          {user?.displayName}
        </Text>
        <Text color={colors.textMuted}>
          {t('profile.phone')} : {user?.phone ? formatTgPhone(user.phone) : ''}
        </Text>
        <Text color={colors.textMuted}>
          {t('profile.roles')} : {(user?.roles ?? []).map((role) => t(`roles.${role}`)).join(', ')}
        </Text>
        {user?.createdAt ? (
          <Text variant="small" color={colors.textMuted}>
            {t('profile.memberSince', { date: formatDateLome(user.createdAt) })}
          </Text>
        ) : null}
      </Card>
      <PushSettings />
      <View style={{ gap: spacing.md }}>
        <NotificationsLink />
        <Button
          variant="secondary"
          label={t(`verification.link.${user?.verificationStatus ?? 'UNVERIFIED'}`)}
          onPress={() => router.push('/verification')}
        />
        <Button
          variant="secondary"
          label={t('messaging.mine')}
          onPress={() => router.push('/conversations')}
        />
        <Button
          variant="secondary"
          label={t('dispute.mine')}
          onPress={() => router.push('/disputes')}
        />
        <Button
          variant="secondary"
          label={t('profile.editName')}
          onPress={() => router.push('/edit-name')}
        />
        <Button
          variant="secondary"
          label={t('profile.changePassword')}
          onPress={() => router.push('/change-password')}
        />
        <Button
          variant="secondary"
          label={t('profile.sessions')}
          onPress={() => router.push('/sessions')}
        />
        {logoutButton}
      </View>
    </Screen>
  );
}
