'use client';

import { formatQuantity, formatXof, type Problem } from '@agriconnect/shared';
import { useRouter } from 'next/navigation';
import { useTranslations } from 'next-intl';
import { useState } from 'react';
import { useIsOffline } from '@/components/network-banner';
import { OfferForm, type OfferBody } from '@/components/offer-form';
import { ProblemAlert } from '@/components/problem-alert';
import { Button } from '@/components/ui/button';
import { callBff } from '@/lib/client-api';

type LastOffer = {
  id: string;
  quantity: string;
  unitPriceXof: number;
  totalXof: number;
  deliveryDate: string | null;
};

/**
 * Actions d'une négociation ouverte : accepter (crée la commande) et contre-proposer pour la
 * partie dont c'est le tour ; rompre pour les deux. Après un refus du serveur (offre dépassée,
 * version périmée…), la page est rechargée pour montrer l'état réel.
 */
export function NegotiationActions({
  id,
  version,
  canAnswer,
  unitLabel,
  lastOffer,
}: {
  id: string;
  version: number;
  canAnswer: boolean;
  unitLabel: string;
  lastOffer: LastOffer | null;
}) {
  const t = useTranslations('Trade');
  const router = useRouter();
  const offline = useIsOffline();
  const [pending, setPending] = useState<'accept' | 'break' | null>(null);
  const [problem, setProblem] = useState<Problem | null>(null);
  // Une clé par contre-offre : renouvelée à chaque ouverture du formulaire.
  const [counterKey, setCounterKey] = useState<string | null>(null);
  const base = `/api/me/negotiations/${encodeURIComponent(id)}`;

  async function accept() {
    if (!lastOffer) return;
    const message = t('confirm.accept', {
      quantity: formatQuantity(lastOffer.quantity),
      unit: unitLabel,
      total: formatXof(lastOffer.totalXof),
    });
    if (!window.confirm(message)) return;
    setPending('accept');
    setProblem(null);
    const result = await callBff<{ id: string }>(`${base}/accept`, 'POST', {
      offerId: lastOffer.id,
      version,
    });
    setPending(null);
    if (result.ok) {
      router.push(`/account/orders/${result.data.id}?created=1`);
      return;
    }
    setProblem(result.problem);
    router.refresh();
  }

  async function breakOff() {
    if (!window.confirm(t('confirm.break'))) return;
    setPending('break');
    setProblem(null);
    const result = await callBff(`${base}/break`, 'POST', { version });
    setPending(null);
    if (!result.ok) setProblem(result.problem);
    router.refresh();
  }

  async function counter(offer: OfferBody): Promise<Problem | null> {
    const result = await callBff(`${base}/offers`, 'POST', {
      idempotencyKey: counterKey,
      offer,
      version,
    });
    if (!result.ok) {
      router.refresh();
      return result.problem;
    }
    setCounterKey(null);
    router.refresh();
    return null;
  }

  if (counterKey) {
    return (
      <div className="flex flex-col gap-4">
        <h2 className="text-lg font-semibold">{t('counterTitle')}</h2>
        <OfferForm
          unitLabel={unitLabel}
          defaults={{
            quantity: lastOffer ? String(Number(lastOffer.quantity)) : '',
            unitPriceXof: lastOffer ? String(lastOffer.unitPriceXof) : '',
            deliveryDate: lastOffer?.deliveryDate ?? null,
            note: '',
          }}
          submitLabel={t('sendCounter')}
          onSubmit={counter}
          onCancel={() => setCounterKey(null)}
        />
      </div>
    );
  }

  return (
    <div className="flex flex-col gap-3">
      <ProblemAlert problem={problem} />
      <div className="flex flex-wrap gap-3">
        {canAnswer ? (
          <>
            <Button
              disabled={offline || pending !== null || !lastOffer}
              aria-busy={pending === 'accept'}
              onClick={() => void accept()}
            >
              {t('actions.accept')}
            </Button>
            <Button
              variant="outline"
              disabled={offline || pending !== null}
              onClick={() => {
                setProblem(null);
                setCounterKey(crypto.randomUUID());
              }}
            >
              {t('actions.counter')}
            </Button>
          </>
        ) : (
          <p className="text-muted-foreground">{t('waitingHint')}</p>
        )}
        <Button
          variant="ghost"
          disabled={offline || pending !== null}
          aria-busy={pending === 'break'}
          onClick={() => void breakOff()}
        >
          {t('actions.break')}
        </Button>
      </div>
    </div>
  );
}
