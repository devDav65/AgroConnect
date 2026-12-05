import { fireEvent, render, screen } from '@testing-library/react-native';
import '@/i18n';
import { PushSettings } from '@/components/push-settings';

let mockStatus = 'off';
let mockOffline = false;
const mockEnable = jest.fn();
const mockDisable = jest.fn(async () => undefined);
jest.mock('@expo/vector-icons', () => ({ MaterialCommunityIcons: () => null }));
jest.mock('@/components/network-banner', () => ({ useIsOffline: () => mockOffline }));
jest.mock('@/lib/push/push', () => ({
  pushStatus: async () => mockStatus,
  enablePush: (...args: unknown[]) => mockEnable(...args),
  disablePush: () => mockDisable(),
}));

beforeEach(() => {
  mockStatus = 'off';
  mockOffline = false;
  jest.clearAllMocks();
});

it("explique le push avant toute demande d'autorisation, puis l'active", async () => {
  mockEnable.mockResolvedValue('on');
  await render(<PushSettings />);
  expect(await screen.findByText(/jamais le contenu d'un message/)).toBeTruthy();
  expect(screen.getByText('Désactivées sur ce téléphone.')).toBeTruthy();
  expect(mockEnable).not.toHaveBeenCalled();

  await fireEvent.press(screen.getByRole('button', { name: 'Activer les notifications push' }));
  expect(mockEnable).toHaveBeenCalledWith('Notifications AgriConnect');
  expect(await screen.findByText('Activées sur ce téléphone.')).toBeTruthy();

  await fireEvent.press(screen.getByRole('button', { name: 'Désactiver les notifications push' }));
  expect(mockDisable).toHaveBeenCalled();
  expect(await screen.findByText('Désactivées sur ce téléphone.')).toBeTruthy();
});

it('renvoie aux réglages du téléphone quand les notifications y sont bloquées', async () => {
  mockStatus = 'denied';
  await render(<PushSettings />);
  expect(
    await screen.findByRole('button', { name: 'Ouvrir les réglages du téléphone' }),
  ).toBeTruthy();
});

it("signale un échec d'activation et indique l'indisponibilité dans Expo Go", async () => {
  mockEnable.mockRejectedValue(new Error('network'));
  await render(<PushSettings />);
  await fireEvent.press(
    await screen.findByRole('button', { name: 'Activer les notifications push' }),
  );
  expect(await screen.findByText(/Activation impossible/)).toBeTruthy();

  mockStatus = 'unsupported';
  await render(<PushSettings />);
  expect(await screen.findByText(/Non disponibles dans cette version/)).toBeTruthy();
});
