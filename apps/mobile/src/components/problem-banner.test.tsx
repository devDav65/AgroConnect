import {
  FORM_MESSAGE_KEYS,
  KNOWN_ERROR_CODES,
  MODERATION_FORM_MESSAGE_KEYS,
} from '@agriconnect/shared';
import { render, screen } from '@testing-library/react-native';
import '@/i18n';
import fr from '@/i18n/fr.json';
import { ProblemBanner } from './problem-banner';

jest.mock('@expo/vector-icons', () => ({ MaterialCommunityIcons: () => null }));

describe('ProblemBanner', () => {
  it.each([
    ['OTP_EXPIRED', "Ce code n'est plus valable. Demandez un nouveau code."],
    ['INVALID_CREDENTIALS', 'Numéro ou mot de passe incorrect.'],
    ['NETWORK', 'Pas de réponse du serveur. Vérifiez votre connexion et réessayez.'],
    ['ACCOUNT_SUSPENDED', "Ce compte est suspendu. Contactez l'assistance AgriConnect."],
  ])('shows the translated message for %s', async (code, text) => {
    await render(<ProblemBanner problem={{ code }} />);
    expect(screen.getByText(text)).toBeOnTheScreen();
  });

  it('adds the remaining attempts to a wrong OTP', async () => {
    await render(<ProblemBanner problem={{ code: 'OTP_INVALID', remainingAttempts: 2 }} />);
    expect(screen.getByText('Code incorrect. Il reste 2 essais.')).toBeOnTheScreen();
  });

  it('explains why a password was refused', async () => {
    await render(<ProblemBanner problem={{ code: 'PASSWORD_TOO_WEAK', reason: 'TOO_COMMON' }} />);
    expect(screen.getByText(/trop courant/)).toBeOnTheScreen();
  });

  it('never shows an unknown server code, only the generic message', async () => {
    await render(<ProblemBanner problem={{ code: 'SOME_NEW_BACKEND_CODE' }} />);
    expect(screen.getByText('Une erreur inattendue est survenue. Réessayez.')).toBeOnTheScreen();
    expect(screen.queryByText(/SOME_NEW_BACKEND_CODE/)).toBeNull();
  });

  it('renders nothing without a problem', async () => {
    await render(<ProblemBanner problem={null} />);
    expect(screen.queryByTestId('problem-banner')).toBeNull();
  });
});

describe('French translations', () => {
  it('cover every known error code', () => {
    const missing = KNOWN_ERROR_CODES.filter((code) => !(code in fr.errors));
    expect(missing).toEqual([]);
  });

  it('cover every form validation key', () => {
    const missing = [...FORM_MESSAGE_KEYS, ...MODERATION_FORM_MESSAGE_KEYS].filter(
      (key) => !(key in fr.forms),
    );
    expect(missing).toEqual([]);
  });
});
