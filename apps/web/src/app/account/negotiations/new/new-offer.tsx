'use client';

import { useRouter } from 'next/navigation';
import { useTranslations } from 'next-intl';
import { useState } from 'react';
import { OfferForm, type OfferBody } from '@/components/offer-form';
import { callBff } from '@/lib/client-api';

type ListingOption = {
  id: string;
  unitCode: string;
  unitLabel: string;
  priceXof: number;
  summary: string;
};

/**
 * Choix de l'annonce (besoin ouvert) et première offre. Même identifiant et même
 * `Idempotency-Key` pour tous les envois de cette page.
 */
export function NewOffer({
  purchaseRequestId,
  sendListingId,
  request,
  listings,
}: {
  purchaseRequestId: string;
  sendListingId: boolean;
  request: {
    unitCode: string;
    quantity: string;
    proposedPriceXof: number | null;
    neededBy: string | null;
  };
  listings: ListingOption[];
}) {
  const t = useTranslations('Trade');
  const router = useRouter();
  const [ids] = useState(() => ({ id: crypto.randomUUID(), key: crypto.randomUUID() }));
  const [chosen, setChosen] = useState(listings[0]?.id ?? '');
  const listing = listings.find((item) => item.id === chosen) ?? listings[0];
  if (!listing) return null;
  const sameUnit = request.unitCode === listing.unitCode;

  async function send(offer: OfferBody) {
    const result = await callBff<{ id: string }>('/api/me/negotiations', 'POST', {
      id: ids.id,
      idempotencyKey: ids.key,
      purchaseRequestId,
      ...(sendListingId ? { listingId: listing?.id } : {}),
      offer,
    });
    if (result.ok) {
      router.push(`/account/negotiations/${result.data.id}?sent=1`);
      return null;
    }
    // Déjà ouverte (envoi précédent ou autre partie) : on montre les négociations de la demande.
    if (result.problem.code === 'NEGOTIATION_ALREADY_EXISTS') {
      router.push(`/account/negotiations?purchaseRequestId=${purchaseRequestId}`);
      return null;
    }
    return result.problem;
  }

  return (
    <>
      {listings.length > 1 ? (
        <fieldset className="flex flex-col gap-2">
          <legend className="mb-2 font-semibold">{t('chooseListing')}</legend>
          {listings.map((item) => (
            <label
              key={item.id}
              className="flex min-h-12 items-center gap-3 rounded-lg border px-3 has-checked:border-primary has-checked:bg-accent"
            >
              <input
                type="radio"
                name="listing"
                value={item.id}
                checked={item.id === listing.id}
                onChange={() => setChosen(item.id)}
                className="size-5 accent-primary"
              />
              {item.summary}
            </label>
          ))}
        </fieldset>
      ) : (
        <p className="text-sm text-muted-foreground">{listing.summary}</p>
      )}
      <OfferForm
        key={listing.id}
        unitLabel={listing.unitLabel}
        defaults={{
          quantity: sameUnit && request.quantity ? String(Number(request.quantity)) : '',
          unitPriceXof: String(
            (sameUnit ? request.proposedPriceXof : null) ?? listing.priceXof ?? '',
          ),
          deliveryDate: request.neededBy,
          note: '',
        }}
        submitLabel={t('sendOffer')}
        onSubmit={send}
      />
    </>
  );
}
