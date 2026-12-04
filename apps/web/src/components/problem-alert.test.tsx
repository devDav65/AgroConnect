// @vitest-environment jsdom
import {
  FORM_MESSAGE_KEYS,
  KNOWN_ERROR_CODES,
  MODERATION_FORM_MESSAGE_KEYS,
  type Problem,
} from '@agriconnect/shared';
import { cleanup, render, screen } from '@testing-library/react';
import { NextIntlClientProvider } from 'next-intl';
import { afterEach, describe, expect, it } from 'vitest';
import fr from '../../messages/fr.json';
import { ProblemAlert } from './problem-alert';

afterEach(cleanup);

function show(problem: Problem | null) {
  return render(
    <NextIntlClientProvider locale="fr" messages={fr} timeZone="Africa/Lome">
      <ProblemAlert problem={problem} />
    </NextIntlClientProvider>,
  );
}

describe('ProblemAlert', () => {
  it.each([
    ['OTP_EXPIRED', "Ce code n'est plus valable. Demandez un nouveau code."],
    ['INVALID_CREDENTIALS', 'Numéro ou mot de passe incorrect.'],
    ['ORIGIN_REJECTED', 'La demande a été refusée par sécurité. Rechargez la page.'],
    ['NETWORK', 'Pas de réponse du serveur. Vérifiez votre connexion et réessayez.'],
  ])('shows the translated message for %s', (code, text) => {
    show({ code });
    expect(screen.getByRole('alert').textContent).toBe(text);
  });

  it('adds the remaining attempts (French plural)', () => {
    show({ code: 'OTP_INVALID', remainingAttempts: 1 });
    expect(screen.getByRole('alert').textContent).toBe('Code incorrect. Il reste 1 essai.');
    cleanup();
    show({ code: 'OTP_INVALID', remainingAttempts: 3 });
    expect(screen.getByRole('alert').textContent).toBe('Code incorrect. Il reste 3 essais.');
  });

  it('explains why a password was refused', () => {
    show({ code: 'PASSWORD_TOO_WEAK', reason: 'CONTAINS_PHONE_NUMBER' });
    expect(screen.getByRole('alert').textContent).toMatch(/numéro de téléphone/);
  });

  it('shows only the generic message for an unknown code', () => {
    show({ code: 'BRAND_NEW_CODE' });
    expect(screen.getByRole('alert').textContent).toBe(
      'Une erreur inattendue est survenue. Réessayez.',
    );
  });

  it('renders nothing without a problem', () => {
    show(null);
    expect(screen.queryByRole('alert')).toBeNull();
  });
});

describe('French messages', () => {
  it('cover every known error code', () => {
    expect(KNOWN_ERROR_CODES.filter((code) => !(code in fr.Errors))).toEqual([]);
  });

  it('cover every form validation key', () => {
    expect(
      [...FORM_MESSAGE_KEYS, ...MODERATION_FORM_MESSAGE_KEYS].filter((key) => !(key in fr.Forms)),
    ).toEqual([]);
  });
});
