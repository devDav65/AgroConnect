import '@/i18n';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { SplashScreen, Stack } from 'expo-router';
import { StatusBar } from 'expo-status-bar';
import { useEffect } from 'react';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';
import { SafeAreaProvider } from 'react-native-safe-area-context';
import { restoreSession } from '@/auth/auth-api';
import { useAuthStore } from '@/auth/auth-store';
import { NetworkBanner } from '@/components/network-banner';
import { usePrefsStore } from '@/lib/prefs-store';
import { colors, typography } from '@/theme/tokens';

void SplashScreen.preventAutoHideAsync();

const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      retry: 1,
      // Réseau lent et cher : pas de rechargement à chaque retour sur l'écran.
      staleTime: 60_000,
      networkMode: 'offlineFirst',
    },
  },
});

export default function RootLayout() {
  const { t } = useTranslation();
  const status = useAuthStore((s) => s.status);
  const language = usePrefsStore((s) => s.language);

  useEffect(() => {
    void Promise.all([usePrefsStore.getState().load(), restoreSession()]);
  }, []);

  const ready = status !== 'loading' && language !== undefined;
  useEffect(() => {
    if (ready) void SplashScreen.hideAsync();
  }, [ready]);

  // Déconnexion : on oublie les données du compte précédent.
  useEffect(() => {
    if (status === 'signedOut') queryClient.clear();
  }, [status]);

  if (!ready) return null;

  const signedIn = status === 'signedIn';
  return (
    <SafeAreaProvider>
      <QueryClientProvider client={queryClient}>
        <StatusBar style="dark" />
        <View style={{ flex: 1, backgroundColor: colors.background }}>
          <NetworkBanner />
          <Stack
            screenOptions={{
              headerStyle: { backgroundColor: colors.surface },
              headerTintColor: colors.primary,
              headerTitleStyle: { ...typography.heading, color: colors.text },
              contentStyle: { backgroundColor: colors.background },
              headerBackButtonDisplayMode: 'minimal',
            }}
          >
            <Stack.Protected guard={language === null}>
              <Stack.Screen name="(onboarding)/language" options={{ title: t('language.title') }} />
            </Stack.Protected>

            <Stack.Protected guard={language !== null && !signedIn}>
              <Stack.Screen name="(auth)/welcome" options={{ headerShown: false }} />
              <Stack.Screen name="(auth)/login" options={{ title: t('login.title') }} />
              <Stack.Screen name="(auth)/register/roles" options={{ title: t('roles.title') }} />
              <Stack.Screen name="(auth)/register/info" options={{ title: t('register.title') }} />
              <Stack.Screen name="(auth)/register/otp" options={{ title: t('otp.title') }} />
              <Stack.Screen
                name="(auth)/forgot-password/phone"
                options={{ title: t('forgot.title') }}
              />
              <Stack.Screen
                name="(auth)/forgot-password/password"
                options={{ title: t('forgot.title') }}
              />
              <Stack.Screen name="(auth)/forgot-password/otp" options={{ title: t('otp.title') }} />
              <Stack.Screen
                name="(auth)/change-language"
                options={{ title: t('language.title') }}
              />
            </Stack.Protected>

            <Stack.Protected guard={language !== null && signedIn}>
              <Stack.Screen name="(app)/index" options={{ title: t('profile.title') }} />
              <Stack.Screen name="(app)/edit-name" options={{ title: t('editName.title') }} />
              <Stack.Screen
                name="(app)/change-password"
                options={{ title: t('changePassword.title') }}
              />
              <Stack.Screen name="(app)/sessions" options={{ title: t('sessions.title') }} />
            </Stack.Protected>

            <Stack.Screen name="status" options={{ title: t('status.title') }} />
          </Stack>
        </View>
      </QueryClientProvider>
    </SafeAreaProvider>
  );
}
