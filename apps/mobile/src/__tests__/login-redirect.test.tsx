import { act } from '@testing-library/react-native';
import { renderRouter, screen } from 'expo-router/testing-library';
import { Text } from 'react-native';
import { useAuthStore } from '@/auth/auth-store';
import { usePrefsStore } from '@/lib/prefs-store';

jest.mock('@/auth/auth-api', () => ({ restoreSession: jest.fn(async () => undefined) }));
jest.mock('@/components/network-banner', () => ({ NetworkBanner: () => null }));
jest.mock('@/lib/identity/identity-photos', () => ({ purgeIdentityPhotos: jest.fn() }));
jest.mock('@/lib/query-client', () => {
  const { QueryClient } = jest.requireActual('@tanstack/react-query');
  return {
    QUERY_CACHE_BUSTER: 'test',
    QUERY_CACHE_MAX_AGE: 1000,
    clearQueryCache: jest.fn(async () => undefined),
    queryClient: new QueryClient(),
    queryPersister: {
      persistClient: async () => undefined,
      restoreClient: async () => undefined,
      removeClient: async () => undefined,
    },
    shouldPersist: () => false,
  };
});

// Outils Node (Jest tourne sous Node ; l'application n'a pas les types de Node).
const fs = jest.requireActual<{
  readdirSync(path: string): string[];
  statSync(path: string): { isDirectory(): boolean };
}>('fs');
const path = jest.requireActual<{
  join(...parts: string[]): string;
  relative(from: string, to: string): string;
  resolve(path: string): string;
}>('path');

/** Toutes les routes réelles de `src/app`, remplacées par un texte ; le vrai `_layout` racine. */
function appRoutes() {
  const root = path.resolve('src/app'); // Jest tourne depuis apps/mobile
  const routes: Record<string, unknown> = {};
  const walk = (dir: string) => {
    for (const name of fs.readdirSync(dir)) {
      const file = path.join(dir, name);
      if (fs.statSync(file).isDirectory()) walk(file);
      else if (name.endsWith('.tsx')) {
        const route = path.relative(root, file).replace(/\.tsx$/, '');
        if (route === '_layout') continue;
        routes[route] = route.endsWith('_layout')
          ? jest.requireActual('expo-router').Slot
          : () => <Text>{`screen:${route}`}</Text>;
      }
    }
  };
  walk(root);
  routes._layout = jest.requireActual('@/app/_layout');
  return routes as Parameters<typeof renderRouter>[0];
}

beforeEach(() => {
  usePrefsStore.setState({ language: 'fr', load: async () => undefined });
});

it("ouvre l'accueil après la connexion, jamais un écran qui attend des paramètres", async () => {
  useAuthStore.setState({ status: 'signedOut' });
  await renderRouter(appRoutes(), { initialUrl: '/login' });
  expect(screen.getByText('screen:(auth)/login')).toBeTruthy();

  await act(async () => useAuthStore.getState().signedIn());
  expect(screen).toHavePathname('/');
  expect(screen.getByText('screen:(app)/(tabs)/index')).toBeTruthy();
});

it('revient à un écran de connexion après la déconnexion', async () => {
  useAuthStore.setState({ status: 'signedIn' });
  await renderRouter(appRoutes(), { initialUrl: '/account' });
  expect(screen.getByText('screen:(app)/(tabs)/account')).toBeTruthy();

  await act(async () => useAuthStore.getState().signedOut());
  expect(screen.getByText(/^screen:\(auth\)\//)).toBeTruthy();
});

it.each(['/my-listings/0190a6f2-0000-7000-8000-000000000001', '/my-listings/edit', '/report'])(
  "n'ouvre aucun écran de l'application sans session, même par un lien direct (%s)",
  async (url) => {
    useAuthStore.setState({ status: 'signedOut' });
    await renderRouter(appRoutes(), { initialUrl: url });
    expect(screen.queryByText(/^screen:\(app\)\//)).toBeNull();
  },
);
