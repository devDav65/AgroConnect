import { fireEvent, render, screen } from '@testing-library/react-native';
import '@/i18n';
import NewDisputeScreen from '@/app/(app)/disputes/new';
import { OrderDispute, OrderRating } from '@/components/order-trust';

jest.mock('@expo/vector-icons', () => ({ MaterialCommunityIcons: () => null }));
const mockReplace = jest.fn();
const mockPush = jest.fn();
jest.mock('expo-router', () => ({
  router: {
    replace: (...a: unknown[]) => mockReplace(...a),
    push: (...a: unknown[]) => mockPush(...a),
  },
  useLocalSearchParams: () => ({ orderId: 'order-1' }),
}));
const mockSetQueryData = jest.fn();
jest.mock('@tanstack/react-query', () => ({
  useQueryClient: () => ({ setQueryData: mockSetQueryData, invalidateQueries: jest.fn() }),
}));
jest.mock('@/components/network-banner', () => ({ useIsOffline: () => false }));

let mockRatings: Record<string, unknown> | undefined;
const mockRate = jest.fn();
const mockOpen = jest.fn();
jest.mock('@/lib/moderation', () => ({
  orderRatingsQueryKey: (id: string) => ['moderation', 'order-ratings', id],
  disputesQueryKey: ['moderation', 'disputes'],
  useOrderRatings: () => ({ data: mockRatings }),
  rateOrder: (...a: unknown[]) => mockRate(...a),
  openDispute: (...a: unknown[]) => mockOpen(...a),
}));

beforeEach(() => {
  jest.clearAllMocks();
  mockRatings = { canRate: true, rateUntil: '2026-12-18T10:00:00Z' };
});

describe('OrderRating', () => {
  it('is hidden until the order is completed', async () => {
    await render(<OrderRating order={{ id: 'order-1', status: 'RECEIVED' }} />);
    expect(screen.queryByText('Évaluation')).toBeNull();
  });

  it('explains blind rating, requires stars, then sends', async () => {
    mockRate.mockResolvedValue({ ok: true, data: { canRate: false, mine: { stars: 4 } } });
    await render(<OrderRating order={{ id: 'order-1', status: 'COMPLETED' }} />);
    expect(
      screen.getByText(
        /reste cachée jusqu'à ce qu'elle vous évalue aussi, ou jusqu'au 18 décembre 2026/,
      ),
    ).toBeOnTheScreen();
    await fireEvent.press(screen.getByRole('button', { name: 'Envoyer mon évaluation' }));
    expect(screen.getByText('Choisissez une note de 1 à 5 étoiles.')).toBeOnTheScreen();
    expect(mockRate).not.toHaveBeenCalled();
    await fireEvent.press(screen.getByRole('radio', { name: '4 étoiles sur 5' }));
    await fireEvent.press(screen.getByRole('button', { name: 'Envoyer mon évaluation' }));
    expect(mockRate).toHaveBeenCalledWith('order-1', { stars: 4, comment: '' });
    expect(mockSetQueryData).toHaveBeenCalledWith(['moderation', 'order-ratings', 'order-1'], {
      canRate: false,
      mine: { stars: 4 },
    });
  });

  it('shows my rating and waits for the other one', async () => {
    mockRatings = { canRate: false, mine: { stars: 5, comment: 'Parfait' } };
    await render(<OrderRating order={{ id: 'order-1', status: 'COMPLETED' }} />);
    expect(screen.getByText('5 étoiles sur 5')).toBeOnTheScreen();
    expect(screen.getByText(/dès qu'elle sera publiée/)).toBeOnTheScreen();
  });
});

describe('disputes', () => {
  it('offers a dispute only on an order that is not cancelled', async () => {
    const { rerender } = await render(<OrderDispute order={{ id: 'o', status: 'CANCELLED' }} />);
    expect(screen.queryByRole('button', { name: 'Ouvrir un litige' })).toBeNull();
    await rerender(<OrderDispute order={{ id: 'o', status: 'COMPLETED' }} />);
    expect(screen.getByRole('button', { name: 'Ouvrir un litige' })).toBeOnTheScreen();
  });

  it('validates the description, opens the dispute and shows it', async () => {
    mockOpen.mockResolvedValue({ ok: true, data: { id: 'dispute-1' } });
    await render(<NewDisputeScreen />);
    expect(screen.getByText(/ni remboursement ni pénalité automatique/)).toBeOnTheScreen();
    await fireEvent.changeText(screen.getByLabelText(/Ce qui s'est passé/), 'Court');
    await fireEvent.press(screen.getByRole('button', { name: 'Ouvrir le litige' }));
    expect(screen.getByText('Décrivez le problème en 10 caractères au moins.')).toBeOnTheScreen();
    await fireEvent.changeText(screen.getByLabelText(/Ce qui s'est passé/), 'Sacs livrés humides.');
    await fireEvent.press(screen.getByRole('button', { name: 'Ouvrir le litige' }));
    expect(mockOpen).toHaveBeenCalledWith('order-1', 'Sacs livrés humides.');
    expect(mockReplace).toHaveBeenCalledWith({
      pathname: '/disputes/[id]',
      params: { id: 'dispute-1', created: '1' },
    });
  });

  it('explains when a dispute is no longer possible', async () => {
    mockOpen.mockResolvedValue({ ok: false, problem: { code: 'DISPUTE_NOT_ALLOWED' } });
    await render(<NewDisputeScreen />);
    await fireEvent.changeText(screen.getByLabelText(/Ce qui s'est passé/), 'Sacs livrés humides.');
    await fireEvent.press(screen.getByRole('button', { name: 'Ouvrir le litige' }));
    expect(await screen.findByText(/jusqu'à 30 jours après sa fin/)).toBeOnTheScreen();
  });
});
