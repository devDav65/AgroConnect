import { formatQuantity, formatXof, type OfferInput, type Problem } from '@agriconnect/shared';
import { useQueryClient } from '@tanstack/react-query';
import { randomUUID } from 'expo-crypto';
import { router, useLocalSearchParams } from 'expo-router';
import { useState, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { api, call } from '@/api/client';
import { ChipGroup } from '@/components/listing-wizard/step-layout';
import { useIsOffline } from '@/components/network-banner';
import { OfferForm } from '@/components/offer-form';
import {
  Banner,
  Card,
  Chip,
  EmptyState,
  ErrorState,
  LoadingState,
  Screen,
  Text,
} from '@/components/ui';
import { problemOf } from '@/lib/account';
import { catalogLabels, useCatalog } from '@/lib/catalog';
import { useListing, useMyListings, type Listing } from '@/lib/listings';
import { usePrefsStore } from '@/lib/prefs-store';
import { useProblemMessage } from '@/lib/problem-message';
import { usePurchaseRequest, type PurchaseRequest } from '@/lib/purchase-requests';
import { tradeKey, type OfferFields } from '@/lib/trade';
import { colors } from '@/theme/tokens';

/**
 * Première offre : sur une demande ciblée acceptée (annonce de la demande), ou sur un besoin
 * ouvert (le producteur choisit une de ses annonces publiées du même produit). En ligne
 * seulement ; même identifiant et même `Idempotency-Key` pour tous les essais de cet écran.
 */
export default function NewNegotiationScreen() {
  const { purchaseRequestId } = useLocalSearchParams<{ purchaseRequestId: string }>();
  const { t } = useTranslation();
  const message = useProblemMessage();
  const request = usePurchaseRequest(purchaseRequestId);

  if (request.isPending) {
    return (
      <Screen>
        <LoadingState label={t('common.loading')} />
      </Screen>
    );
  }
  if (!request.data) {
    return (
      <Screen>
        <ErrorState
          title={t('purchaseRequest.loadError')}
          message={message(problemOf(request.error))}
          action={{ label: t('common.retry'), onPress: () => void request.refetch() }}
        />
      </Screen>
    );
  }
  return request.data.kind === 'OPEN' ? (
    <NeedOffer request={request.data} />
  ) : (
    <TargetedOffer request={request.data} />
  );
}

/** Demande ciblée : l'offre porte sur l'annonce de la demande. */
function TargetedOffer({ request }: { request: PurchaseRequest }) {
  const { t } = useTranslation();
  const listing = useListing(request.listingId ?? '');
  if (listing.isPending) {
    return (
      <Screen>
        <LoadingState label={t('common.loading')} />
      </Screen>
    );
  }
  if (!listing.data) {
    return (
      <Screen>
        <ErrorState
          title={t('listing.loadError')}
          action={{ label: t('common.retry'), onPress: () => void listing.refetch() }}
        />
      </Screen>
    );
  }
  return <OfferScreen request={request} listing={listing.data} sendListingId={false} />;
}

/** Besoin ouvert : le producteur choisit une de ses annonces publiées du même produit. */
function NeedOffer({ request }: { request: PurchaseRequest }) {
  const { t } = useTranslation();
  const language = usePrefsStore((s) => s.language);
  const labels = catalogLabels(useCatalog().data, language);
  const mine = useMyListings();
  const candidates = (mine.data?.items ?? []).filter(
    (listing) => listing.status === 'PUBLISHED' && listing.productCode === request.productCode,
  );
  const [chosen, setChosen] = useState<string | null>(null);
  const listing = candidates.find((c) => c.id === chosen) ?? candidates[0];

  if (mine.isPending) {
    return (
      <Screen>
        <LoadingState label={t('common.loading')} />
      </Screen>
    );
  }
  if (mine.isError && !mine.data) {
    return (
      <Screen>
        <ErrorState
          title={t('sell.loadError')}
          action={{ label: t('common.retry'), onPress: () => void mine.refetch() }}
        />
      </Screen>
    );
  }
  if (!listing) {
    return (
      <Screen>
        <EmptyState
          title={t('trade.noListingForNeed', { product: labels.product(request.productCode) })}
          message={t('trade.noListingForNeedHint')}
          action={{ label: t('sell.new'), onPress: () => router.replace('/sell') }}
        />
      </Screen>
    );
  }
  return (
    <OfferScreen
      key={listing.id}
      request={request}
      listing={listing}
      sendListingId
      picker={
        candidates.length > 1 ? (
          <ChipGroup label={t('trade.chooseListing')}>
            {candidates.map((c) => (
              <Chip
                key={c.id}
                label={`${formatQuantity(c.quantity ?? '0')} × ${labels.unit(c.unitCode)} · ${formatXof(c.priceXof ?? 0)}`}
                selected={c.id === listing.id}
                onPress={() => setChosen(c.id ?? null)}
              />
            ))}
          </ChipGroup>
        ) : null
      }
    />
  );
}

function OfferScreen({
  request,
  listing,
  sendListingId,
  picker,
}: {
  request: PurchaseRequest;
  listing: Listing;
  sendListingId: boolean;
  picker?: ReactNode;
}) {
  const { t } = useTranslation();
  const offline = useIsOffline();
  const queryClient = useQueryClient();
  const language = usePrefsStore((s) => s.language);
  const labels = catalogLabels(useCatalog().data, language);
  const [ids] = useState(() => ({ id: randomUUID(), key: randomUUID() }));
  const [sending, setSending] = useState(false);
  const [problem, setProblem] = useState<Problem | null>(null);
  const unit = labels.unit(listing.unitCode);
  const sameUnit = request.unitCode === listing.unitCode;
  const defaults: OfferInput = {
    quantity: sameUnit && request.quantity ? String(Number(request.quantity)) : '',
    unitPriceXof: String(
      (sameUnit ? request.proposedPriceXof : undefined) ?? listing.priceXof ?? '',
    ),
    deliveryDate: request.neededBy ?? null,
    note: '',
  };

  async function send(offer: OfferFields) {
    setSending(true);
    setProblem(null);
    const result = await call(() =>
      api.POST('/api/v1/negotiations', {
        params: { header: { 'Idempotency-Key': ids.key } },
        body: {
          id: ids.id,
          purchaseRequestId: request.id ?? '',
          ...(sendListingId ? { listingId: listing.id } : {}),
          offer,
        },
      }),
    );
    let id: string | undefined = result.ok ? result.data.id : undefined;
    if (!result.ok && result.problem.code === 'NEGOTIATION_ALREADY_EXISTS') {
      // Déjà ouverte (par un essai précédent ou par l'autre partie) : on l'affiche.
      const existing = await call(() =>
        api.GET('/api/v1/me/negotiations', {
          params: { query: { purchaseRequestId: request.id ?? '', size: 100 } },
        }),
      );
      id = existing.ok
        ? existing.data.items?.find((n) => n.listingId === listing.id)?.id
        : undefined;
    }
    setSending(false);
    if (!id) {
      if (!result.ok) setProblem(result.problem);
      return;
    }
    await queryClient.invalidateQueries({ queryKey: tradeKey });
    router.replace({ pathname: '/negotiations/[id]', params: { id, sent: '1' } });
  }

  return (
    <Screen>
      {offline ? <Banner tone="offline" message={t('trade.offline')} /> : null}
      <Text color={colors.textMuted}>{t('trade.newHint')}</Text>
      <Card>
        <Text variant="bodyStrong">{labels.product(listing.productCode)}</Text>
        <Text variant="small" color={colors.textMuted}>
          {t('trade.listingFacts', {
            quantity: formatQuantity(listing.quantity ?? '0'),
            unit,
            price: formatXof(listing.priceXof ?? 0),
          })}
        </Text>
        <Text variant="small" color={colors.textMuted}>
          {t('trade.requestFacts', {
            quantity: formatQuantity(request.quantity ?? '0'),
            unit: labels.unit(request.unitCode),
          })}
        </Text>
      </Card>
      {picker}
      <OfferForm
        unitLabel={unit}
        defaults={defaults}
        submitLabel={t('trade.sendOffer')}
        sending={sending}
        disabled={offline}
        disabledHint={t('common.offlineDisabled')}
        problem={problem}
        onSubmit={(offer) => void send(offer)}
      />
    </Screen>
  );
}
