import { fireEvent, render, screen } from '@testing-library/react-native';
import '@/i18n';
import ReportScreen from '@/app/(app)/report';

jest.mock('@expo/vector-icons', () => ({ MaterialCommunityIcons: () => null }));

const mockParams: Record<string, string> = {};
jest.mock('expo-router', () => ({
  router: { back: jest.fn(), push: jest.fn() },
  useLocalSearchParams: () => mockParams,
}));

let mockOffline = false;
jest.mock('@/components/network-banner', () => ({ useIsOffline: () => mockOffline }));

const mockSendReport = jest.fn();
jest.mock('@/lib/moderation', () => ({
  sendReport: (...args: unknown[]) => mockSendReport(...args),
}));

const LISTING = '0190a6f2-0000-7000-8000-000000000001';

beforeEach(() => {
  mockOffline = false;
  mockSendReport.mockReset();
  Object.assign(mockParams, { targetType: 'LISTING', targetId: LISTING, subject: 'Maïs' });
});

describe('ReportScreen', () => {
  it('requires a reason before sending', async () => {
    await render(<ReportScreen />);
    await fireEvent.press(screen.getByRole('button', { name: 'Envoyer le signalement' }));
    expect(await screen.findByText('Choisissez un motif.')).toBeOnTheScreen();
    expect(mockSendReport).not.toHaveBeenCalled();
  });

  it('sends the reason and comment, then thanks the user', async () => {
    mockSendReport.mockResolvedValue({ ok: true, data: {} });
    await render(<ReportScreen />);
    await fireEvent.press(screen.getByRole('radio', { name: /Informations fausses/ }));
    await fireEvent.changeText(screen.getByLabelText(/Commentaire/), ' Prix faux ');
    await fireEvent.press(screen.getByRole('button', { name: 'Envoyer le signalement' }));
    expect(await screen.findByText('Signalement envoyé')).toBeOnTheScreen();
    expect(mockSendReport).toHaveBeenCalledWith('LISTING', LISTING, {
      reason: 'WRONG_INFO',
      comment: 'Prix faux',
    });
  });

  it('explains a duplicate report', async () => {
    mockSendReport.mockResolvedValue({ ok: false, problem: { code: 'REPORT_ALREADY_EXISTS' } });
    await render(<ReportScreen />);
    await fireEvent.press(screen.getByRole('radio', { name: /Arnaque/ }));
    await fireEvent.press(screen.getByRole('button', { name: 'Envoyer le signalement' }));
    expect(await screen.findByText(/déjà signalé ce contenu/)).toBeOnTheScreen();
  });

  it('needs a connection: no queue', async () => {
    mockOffline = true;
    await render(<ReportScreen />);
    expect(screen.getAllByText('Connexion nécessaire pour envoyer un signalement.')).not.toEqual(
      [],
    );
    expect(screen.getByRole('button', { name: 'Envoyer le signalement' })).toBeDisabled();
  });

  it('refuses an unknown target type', async () => {
    mockParams.targetType = 'PURCHASE_REQUEST';
    await render(<ReportScreen />);
    expect(screen.getByText('Ce contenu ne peut pas être signalé.')).toBeOnTheScreen();
  });
});
