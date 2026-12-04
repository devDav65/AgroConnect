import { fireEvent, render, screen } from '@testing-library/react-native';
import '@/i18n';
import VerificationScreen from '@/app/(app)/verification';

jest.mock('@expo/vector-icons', () => ({ MaterialCommunityIcons: () => null }));
jest.mock('expo-image', () => ({ Image: () => null }));
jest.mock('expo-network', () => ({ addNetworkStateListener: () => ({ remove: jest.fn() }) }));
jest.mock('@tanstack/react-query', () => ({
  useQueryClient: () => ({ invalidateQueries: jest.fn() }),
}));

let mockOffline = false;
jest.mock('@/components/network-banner', () => ({ useIsOffline: () => mockOffline }));

const mockPurge = jest.fn();
const mockPick = jest.fn();
jest.mock('@/lib/identity/identity-photos', () => ({
  identityDeps: {},
  deleteIdentityPhoto: jest.fn(),
  pickIdentityPhoto: (...args: unknown[]) => mockPick(...args),
  purgeIdentityPhotos: () => mockPurge(),
}));

let mockVerification: Record<string, unknown> = {};
jest.mock('@/lib/account', () => ({
  meQueryKey: ['me'],
  problemOf: () => ({ code: 'UNKNOWN' }),
  useMe: () => ({ data: { id: 'me', verificationStatus: mockVerification.accountStatus } }),
}));
jest.mock('@/lib/moderation', () => ({
  verificationQueryKey: ['moderation', 'verification'],
  useMyVerification: () => ({ isPending: false, data: mockVerification, refetch: jest.fn() }),
}));

beforeEach(() => {
  jest.clearAllMocks();
  mockOffline = false;
  mockVerification = { accountStatus: 'UNVERIFIED', consentVersion: 'identity-2026-12' };
});

describe('VerificationScreen', () => {
  it('purges leftover identity photos when opened', async () => {
    await render(<VerificationScreen />);
    expect(mockPurge).toHaveBeenCalled();
  });

  it('asks for consent before any photo', async () => {
    await render(<VerificationScreen />);
    expect(screen.getAllByRole('button', { name: 'Prendre une photo' })[0]).toBeDisabled();
    await fireEvent.press(screen.getByRole('checkbox', { name: /J'accepte/ }));
    expect(screen.getAllByRole('button', { name: 'Prendre une photo' })[0]).toBeEnabled();
    expect(screen.getByRole('button', { name: 'Envoyer ma demande' })).toBeDisabled();
  });

  it('offline: clear message, nothing can be taken or sent', async () => {
    mockOffline = true;
    await render(<VerificationScreen />);
    expect(
      screen.getByText(/Connexion nécessaire pour envoyer vos justificatifs/),
    ).toBeOnTheScreen();
    await fireEvent.press(screen.getByRole('checkbox', { name: /J'accepte/ }));
    for (const button of screen.getAllByRole('button', { name: 'Prendre une photo' })) {
      expect(button).toBeDisabled();
    }
    expect(screen.getByRole('button', { name: 'Envoyer ma demande' })).toBeDisabled();
  });

  it('shows a pending request without the form', async () => {
    mockVerification = { accountStatus: 'PENDING', submittedAt: '2026-12-04T10:00:00Z' };
    await render(<VerificationScreen />);
    expect(screen.getByText("En cours d'examen")).toBeOnTheScreen();
    expect(screen.queryByRole('button', { name: 'Envoyer ma demande' })).toBeNull();
  });

  it('shows the rejection reason and lets the user try again', async () => {
    mockVerification = { accountStatus: 'REJECTED', rejectionReason: 'Photo floue' };
    await render(<VerificationScreen />);
    expect(screen.getByText('Motif : Photo floue')).toBeOnTheScreen();
    expect(screen.getByRole('button', { name: 'Envoyer ma demande' })).toBeOnTheScreen();
  });
});
