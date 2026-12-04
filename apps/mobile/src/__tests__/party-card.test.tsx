import { render, screen } from '@testing-library/react-native';
import '@/i18n';
import { PartyCard } from '@/components/party-card';

jest.mock('@expo/vector-icons', () => ({ MaterialCommunityIcons: () => null }));
jest.mock('expo-router', () => ({ router: { push: jest.fn() } }));
jest.mock('@/lib/account', () => ({ useMe: () => ({ data: { id: 'me' } }) }));

let mockSummary: { average: number; count: number } | undefined;
jest.mock('@/lib/moderation', () => ({
  ...jest.requireActual('@/lib/moderation'),
  useRatingSummary: () => ({ data: mockSummary }),
}));

beforeEach(() => {
  mockSummary = { average: 4.25, count: 3 };
});

describe('PartyCard', () => {
  it('shows the name, the verified badge, the rating and a report button', async () => {
    await render(
      <PartyCard title="Vendeur" party={{ id: 'u1', displayName: 'Afi', verified: true }} />,
    );
    expect(screen.getByText('Afi')).toBeOnTheScreen();
    expect(screen.getByLabelText(/Compte vérifié/)).toBeOnTheScreen();
    expect(screen.getByText('4,3 sur 5 · 3 évaluations')).toBeOnTheScreen();
    expect(screen.getByRole('button', { name: 'Signaler ce compte' })).toBeOnTheScreen();
  });

  it('has no badge for an unverified account and says when there is no rating', async () => {
    mockSummary = { average: 0, count: 0 };
    await render(
      <PartyCard title="Acheteur" party={{ id: 'u2', displayName: 'Kossi', verified: false }} />,
    );
    expect(screen.queryByTestId('verified-badge')).toBeNull();
    expect(screen.getByText("Pas encore d'évaluation")).toBeOnTheScreen();
  });

  it('never offers to report oneself', async () => {
    await render(
      <PartyCard title="Vendeur" party={{ id: 'me', displayName: 'Moi', verified: false }} />,
    );
    expect(screen.queryByRole('button', { name: 'Signaler ce compte' })).toBeNull();
  });
});
