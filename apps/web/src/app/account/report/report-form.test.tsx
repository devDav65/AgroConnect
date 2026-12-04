// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { NextIntlClientProvider } from 'next-intl';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import fr from '../../../../messages/fr.json';
import { ReportForm } from './report-form';

const callBff = vi.fn();
vi.mock('@/lib/client-api', () => ({ callBff: (...args: unknown[]) => callBff(...args) }));
vi.mock('next/navigation', () => ({ useRouter: () => ({ back: vi.fn() }) }));
let offline = false;
vi.mock('@/components/network-banner', () => ({ useIsOffline: () => offline }));

const TARGET = '0190a6f2-0000-7000-8000-000000000001';

afterEach(cleanup);
beforeEach(() => {
  callBff.mockReset();
  offline = false;
});

function show() {
  return render(
    <NextIntlClientProvider locale="fr" messages={fr} timeZone="Africa/Lome">
      <ReportForm targetType="LISTING" targetId={TARGET} />
    </NextIntlClientProvider>,
  );
}

describe('ReportForm', () => {
  it('requires a reason', async () => {
    show();
    fireEvent.click(screen.getByRole('button', { name: 'Envoyer le signalement' }));
    expect(await screen.findByText('Choisissez un motif.')).toBeTruthy();
    expect(callBff).not.toHaveBeenCalled();
  });

  it('sends the report to the BFF and thanks the user', async () => {
    callBff.mockResolvedValue({ ok: true, data: null });
    show();
    fireEvent.click(screen.getByLabelText(/Produit interdit/));
    fireEvent.click(screen.getByRole('button', { name: 'Envoyer le signalement' }));
    expect(await screen.findByText('Signalement envoyé')).toBeTruthy();
    expect(callBff).toHaveBeenCalledWith('/api/me/reports', 'POST', {
      targetType: 'LISTING',
      targetId: TARGET,
      reason: 'PROHIBITED',
      comment: '',
    });
  });

  it('offline: explains and disables sending', () => {
    offline = true;
    show();
    expect(screen.getByText('Connexion nécessaire pour envoyer un signalement.')).toBeTruthy();
    expect(
      (screen.getByRole('button', { name: 'Envoyer le signalement' }) as HTMLButtonElement)
        .disabled,
    ).toBe(true);
  });
});
