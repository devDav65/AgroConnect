import { listingQuantitySchema, type Problem } from '@agriconnect/shared';
import { useQueryClient } from '@tanstack/react-query';
import { router, useLocalSearchParams } from 'expo-router';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { api, call } from '@/api/client';
import { QuantityStep } from '@/components/listing-wizard/quantity-step';
import { useIsOffline } from '@/components/network-banner';
import { ProblemBanner } from '@/components/problem-banner';
import { Banner, ErrorState, LoadingState, Screen, Text } from '@/components/ui';
import { catalogLabels, useCatalog } from '@/lib/catalog';
import { listingQueryKey, myListingsQueryKey, useListing, type Listing } from '@/lib/listings';
import { usePrefsStore } from '@/lib/prefs-store';
import { colors } from '@/theme/tokens';

/**
 * Modifier la quantité, l'unité et le prix d'une annonce publiée (PUT avec `version` : une
 * modification faite entre-temps ailleurs est détectée). En ligne seulement.
 */
export default function EditMyListingScreen() {
  const { id } = useLocalSearchParams<{ id: string }>();
  const { t } = useTranslation();
  const offline = useIsOffline();
  const queryClient = useQueryClient();
  const language = usePrefsStore((s) => s.language);
  const catalog = useCatalog();
  const labels = catalogLabels(catalog.data, language);
  const listing = useListing(id);
  const [saving, setSaving] = useState(false);
  const [problem, setProblem] = useState<Problem | null>(null);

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

  const data = listing.data;

  async function save(changes: {
    quantity?: string;
    unitCode?: string;
    priceXof?: string;
    negotiable?: boolean;
  }) {
    const terms = listingQuantitySchema.parse({
      quantity: changes.quantity ?? data.quantity ?? '',
      unitCode: changes.unitCode ?? data.unitCode ?? '',
      priceXof: changes.priceXof ?? String(data.priceXof ?? ''),
      negotiable: changes.negotiable ?? data.negotiable ?? false,
    });
    setSaving(true);
    setProblem(null);
    const result = await call(() =>
      api.PUT('/api/v1/listings/{id}', {
        params: { path: { id } },
        body: {
          version: data.version ?? 0,
          listing: {
            productCode: data.productCode ?? '',
            ...terms,
            availableFrom: data.availableFrom ?? '',
            ...(data.availableUntil ? { availableUntil: data.availableUntil } : {}),
            regionCode: data.regionCode ?? '',
            ...(data.locality ? { locality: data.locality } : {}),
            ...(data.location ? { location: data.location } : {}),
            ...(data.description ? { description: data.description } : {}),
            photoIds: (data.photos ?? []).map((photo) => photo.id ?? ''),
          },
        },
      }),
    );
    setSaving(false);
    if (!result.ok) {
      setProblem(result.problem);
      // Modifiée ailleurs entre-temps : on recharge la dernière version.
      if (result.problem.code === 'CONFLICT') void listing.refetch();
      return;
    }
    queryClient.setQueryData(listingQueryKey(id), result.data as Listing);
    await queryClient.invalidateQueries({ queryKey: myListingsQueryKey });
    await queryClient.invalidateQueries({ queryKey: ['listings', 'search'] });
    router.back();
  }

  return (
    <Screen>
      {offline ? <Banner tone="offline" message={t('myListing.offline')} /> : null}
      <Text color={colors.textMuted}>{t('myListing.editHint')}</Text>
      <ProblemBanner problem={problem} />
      <QuantityStep
        key={data.version}
        value={{
          quantity: data.quantity ?? '',
          unitCode: data.unitCode ?? '',
          priceXof: String(data.priceXof ?? ''),
          negotiable: data.negotiable ?? false,
        }}
        catalog={catalog.data}
        labels={labels}
        nextLabel={t('common.save')}
        busy={saving}
        onNext={(changes) => {
          if (!offline) void save(changes);
        }}
      />
    </Screen>
  );
}
