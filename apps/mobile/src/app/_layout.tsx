import '@/i18n';
import { PersistQueryClientProvider } from '@tanstack/react-query-persist-client';
import { SplashScreen, Stack } from 'expo-router';
import { StatusBar } from 'expo-status-bar';
import { useEffect } from 'react';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';
import { SafeAreaProvider } from 'react-native-safe-area-context';
import { restoreSession } from '@/auth/auth-api';
import { useAuthStore } from '@/auth/auth-store';
import { NetworkBanner } from '@/components/network-banner';
import { purgeIdentityPhotos } from '@/lib/identity/identity-photos';
import { usePrefsStore } from '@/lib/prefs-store';
import {
  QUERY_CACHE_BUSTER,
  QUERY_CACHE_MAX_AGE,
  clearQueryCache,
  queryClient,
  queryPersister,
  shouldPersist,
} from '@/lib/query-client';
import { colors, typography } from '@/theme/tokens';

void SplashScreen.preventAutoHideAsync();

/**
 * Écran de repli quand la garde change (connexion) : l'accueil. Sans ancre, Expo Router prend la
 * première route disponible dans l'ordre des fichiers, par exemple `/report` sans paramètres.
 */
export const unstable_settings = { anchor: '(app)/(tabs)' };

export default function RootLayout() {
  const { t } = useTranslation();
  const status = useAuthStore((s) => s.status);
  const language = usePrefsStore((s) => s.language);

  useEffect(() => {
    // Photos de pièce d'identité laissées par un envoi interrompu (application fermée).
    purgeIdentityPhotos();
    void Promise.all([usePrefsStore.getState().load(), restoreSession()]);
  }, []);

  const ready = status !== 'loading' && language !== undefined;
  useEffect(() => {
    if (ready) void SplashScreen.hideAsync();
  }, [ready]);

  // Déconnexion : on oublie les données du compte précédent (mémoire et cache persisté).
  useEffect(() => {
    if (status === 'signedOut') void clearQueryCache();
  }, [status]);

  if (!ready) return null;

  const signedIn = status === 'signedIn';
  return (
    <SafeAreaProvider>
      <PersistQueryClientProvider
        client={queryClient}
        persistOptions={{
          persister: queryPersister,
          maxAge: QUERY_CACHE_MAX_AGE,
          buster: QUERY_CACHE_BUSTER,
          dehydrateOptions: { shouldDehydrateQuery: shouldPersist },
        }}
      >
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
              <Stack.Screen name="(app)/(tabs)" options={{ headerShown: false }} />
              <Stack.Screen
                name="(app)/search-filters"
                options={{ title: t('filters.title'), presentation: 'modal' }}
              />
              <Stack.Screen name="(app)/listings/[id]" options={{ title: t('listing.title') }} />
              <Stack.Screen
                name="(app)/my-listings/[id]"
                options={{ title: t('myListing.title') }}
              />
              <Stack.Screen
                name="(app)/my-listings/edit"
                options={{ title: t('myListing.editTitle') }}
              />
              <Stack.Screen
                name="(app)/purchase-requests/index"
                options={{ title: t('purchaseRequest.mine') }}
              />
              <Stack.Screen
                name="(app)/purchase-requests/new"
                options={{ title: t('purchaseRequest.newTitle') }}
              />
              <Stack.Screen
                name="(app)/purchase-requests/received"
                options={{ title: t('purchaseRequest.received') }}
              />
              <Stack.Screen
                name="(app)/purchase-requests/needs"
                options={{ title: t('purchaseRequest.needs') }}
              />
              <Stack.Screen
                name="(app)/purchase-requests/[id]"
                options={{ title: t('purchaseRequest.title') }}
              />
              <Stack.Screen name="(app)/negotiations/index" options={{ title: t('trade.mine') }} />
              <Stack.Screen
                name="(app)/negotiations/new"
                options={{ title: t('trade.newTitle') }}
              />
              <Stack.Screen name="(app)/negotiations/[id]" options={{ title: t('trade.title') }} />
              <Stack.Screen name="(app)/orders/index" options={{ title: t('trade.order.mine') }} />
              <Stack.Screen name="(app)/orders/[id]" options={{ title: t('trade.order.title') }} />
              <Stack.Screen
                name="(app)/conversations/index"
                options={{ title: t('messaging.mine') }}
              />
              <Stack.Screen
                name="(app)/conversations/[id]"
                options={{ title: t('messaging.title') }}
              />
              <Stack.Screen
                name="(app)/notifications"
                options={{ title: t('notifications.title') }}
              />
              <Stack.Screen
                name="(app)/listing-draft/[id]"
                options={{ title: t('wizard.title') }}
              />
              <Stack.Screen name="(app)/edit-name" options={{ title: t('editName.title') }} />
              <Stack.Screen
                name="(app)/change-password"
                options={{ title: t('changePassword.title') }}
              />
              <Stack.Screen name="(app)/sessions" options={{ title: t('sessions.title') }} />
              <Stack.Screen name="(app)/report" options={{ title: t('report.screenTitle') }} />
              <Stack.Screen name="(app)/disputes/index" options={{ title: t('dispute.mine') }} />
              <Stack.Screen name="(app)/disputes/new" options={{ title: t('dispute.newTitle') }} />
              <Stack.Screen name="(app)/disputes/[id]" options={{ title: t('dispute.title') }} />
              <Stack.Screen
                name="(app)/verification"
                options={{ title: t('verification.title') }}
              />
            </Stack.Protected>

            <Stack.Screen name="status" options={{ title: t('status.title') }} />
          </Stack>
        </View>
      </PersistQueryClientProvider>
    </SafeAreaProvider>
  );
}
