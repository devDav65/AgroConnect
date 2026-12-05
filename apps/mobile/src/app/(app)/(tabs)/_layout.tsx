import { MaterialCommunityIcons } from '@expo/vector-icons';
import { Tabs } from 'expo-router';
import { useTranslation } from 'react-i18next';
import type { ColorValue } from 'react-native';
import { useMe } from '@/lib/account';
import { useOutboxTriggers } from '@/lib/outbox/use-outbox';
import { usePushNotifications } from '@/lib/push/use-push';
import { colors, typography } from '@/theme/tokens';

type IconName = keyof typeof MaterialCommunityIcons.glyphMap;

function icon(name: IconName) {
  return function TabIcon({ color, size }: { color: ColorValue; size: number }) {
    return <MaterialCommunityIcons name={name} color={color as string} size={size} />;
  };
}

/**
 * Onglets de l'espace connecté (ADR 0008) : « Acheter », « Vendre » (producteurs seulement),
 * « Compte ». Toujours un libellé sous l'icône.
 */
export default function TabsLayout() {
  const { t } = useTranslation();
  const me = useMe();
  const isProducer = me.data?.roles?.includes('PRODUCER') ?? false;
  useOutboxTriggers();
  usePushNotifications();

  return (
    <Tabs
      screenOptions={{
        headerStyle: { backgroundColor: colors.surface },
        headerTitleStyle: { ...typography.heading, color: colors.text },
        tabBarActiveTintColor: colors.primary,
        tabBarInactiveTintColor: colors.textMuted,
        tabBarLabelStyle: { fontSize: 13 },
        tabBarStyle: { minHeight: 60, paddingTop: 4 },
        sceneStyle: { backgroundColor: colors.background },
      }}
    >
      <Tabs.Screen
        name="index"
        options={{ title: t('tabs.buy'), tabBarIcon: icon('basket-outline') }}
      />
      <Tabs.Screen
        name="sell"
        options={{
          title: t('tabs.sell'),
          tabBarIcon: icon('storefront-outline'),
          href: isProducer ? undefined : null,
        }}
      />
      <Tabs.Screen
        name="account"
        options={{ title: t('tabs.account'), tabBarIcon: icon('account-circle-outline') }}
      />
    </Tabs>
  );
}
