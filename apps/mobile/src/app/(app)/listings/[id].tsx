import { formatDateLome, formatQuantity, formatXof } from '@agriconnect/shared';
import { Image } from 'expo-image';
import { router, Stack, useLocalSearchParams } from 'expo-router';
import { useTranslation } from 'react-i18next';
import { ScrollView, StyleSheet, useWindowDimensions, View } from 'react-native';
import { useIsOffline } from '@/components/network-banner';
import { PartyCard } from '@/components/party-card';
import { Banner, Button, Card, ErrorState, LoadingState, Screen, Text } from '@/components/ui';
import { problemOf, useMe } from '@/lib/account';
import { catalogLabels, useCatalog } from '@/lib/catalog';
import { useListing, type Listing } from '@/lib/listings';
import { usePrefsStore } from '@/lib/prefs-store';
import { useProblemMessage } from '@/lib/problem-message';
import { colors, radius, spacing } from '@/theme/tokens';

/** Fiche d'une annonce : photos, quantité, prix demandé, disponibilité, lieu, vendeur. */
export default function ListingScreen() {
  const { id } = useLocalSearchParams<{ id: string }>();
  const { t } = useTranslation();
  const message = useProblemMessage();
  const offline = useIsOffline();
  const language = usePrefsStore((s) => s.language);
  const labels = catalogLabels(useCatalog().data, language);
  const listing = useListing(id);

  if (listing.isPending) {
    return (
      <Screen>
        <LoadingState label={t('common.loading')} />
      </Screen>
    );
  }
  if (listing.isError && !listing.data) {
    return (
      <Screen>
        <ErrorState
          title={t('listing.loadError')}
          message={message(problemOf(listing.error))}
          action={{ label: t('common.retry'), onPress: () => void listing.refetch() }}
        />
      </Screen>
    );
  }

  const data = listing.data;
  const product = labels.product(data.productCode);
  const unit = labels.unit(data.unitCode);
  return (
    <Screen>
      <Stack.Screen options={{ title: product }} />
      {offline ? <Banner tone="offline" message={t('listing.cachedOffline')} /> : null}
      {data.status === 'REMOVED' ? (
        <Banner
          tone="danger"
          message={[t('trust.listingRemoved'), data.removalReason].filter(Boolean).join(' ')}
        />
      ) : null}
      <Photos listing={data} />
      <Card>
        <Text variant="title">{product}</Text>
        <Text variant="small" color={colors.textMuted}>
          {labels.category(data.categoryCode)}
        </Text>
        <Text variant="heading" color={colors.primary}>
          {t('listing.pricePerUnit', { price: formatXof(data.priceXof ?? 0), unit })}
        </Text>
        <Text variant="small" color={colors.textMuted}>
          {t('listing.askedPrice')}{' '}
          {data.negotiable ? t('listing.negotiable') : t('listing.fixedPrice')}
        </Text>
      </Card>
      <Card>
        <Fact
          label={t('listing.quantity')}
          value={`${formatQuantity(data.quantity ?? '0')} × ${unit}`}
        />
        {data.quantityBaseKg ? (
          <Fact
            label={t('listing.quantityKg')}
            value={`${formatQuantity(data.quantityBaseKg)} kg`}
          />
        ) : null}
        <Fact
          label={t('listing.available')}
          value={
            data.availableUntil
              ? t('listing.availableBetween', {
                  from: formatDateLome(data.availableFrom ?? ''),
                  until: formatDateLome(data.availableUntil),
                })
              : t('listing.availableFrom', { from: formatDateLome(data.availableFrom ?? '') })
          }
        />
        <Fact
          label={t('listing.place')}
          value={[data.locality, labels.region(data.regionCode)].filter(Boolean).join(', ')}
        />
        {data.distanceKm != null ? (
          <Fact
            label={t('listing.distance')}
            value={
              data.distanceKm < 1
                ? t('listing.distanceUnder1')
                : t('listing.distanceKm', { km: data.distanceKm })
            }
          />
        ) : null}
      </Card>
      {data.description ? (
        <Card>
          <Text variant="bodyStrong">{t('listing.description')}</Text>
          <Text>{data.description}</Text>
        </Card>
      ) : null}
      <PartyCard title={t('listing.seller')} party={data.seller} />
      <RequestAction listing={data} />
      {data.mine ? null : (
        <Button
          variant="text"
          label={t('report.listing')}
          onPress={() =>
            router.push({
              pathname: '/report',
              params: { targetType: 'LISTING', targetId: data.id ?? '', subject: product },
            })
          }
        />
      )}
    </Screen>
  );
}

/** « Demander ce produit » : acheteurs, sur l'annonce publiée d'un autre. En ligne seulement. */
function RequestAction({ listing }: { listing: Listing }) {
  const { t } = useTranslation();
  const offline = useIsOffline();
  const me = useMe();
  if (listing.mine || listing.status !== 'PUBLISHED') return null;
  if (!me.data?.roles?.includes('BUYER')) {
    return <Text color={colors.textMuted}>{t('purchaseRequest.buyersOnly')}</Text>;
  }
  return (
    <View style={styles.fact}>
      <Button
        label={t('purchaseRequest.requestThis')}
        disabled={offline}
        accessibilityHint={offline ? t('common.offlineDisabled') : undefined}
        onPress={() =>
          router.push({
            pathname: '/purchase-requests/new',
            params: { listingId: listing.id ?? '' },
          })
        }
      />
      <Text variant="small" color={colors.textMuted}>
        {t('purchaseRequest.requestThisHint')}
      </Text>
    </View>
  );
}

function Fact({ label, value }: { label: string; value: string }) {
  return (
    <View style={styles.fact}>
      <Text variant="small" color={colors.textMuted}>
        {label}
      </Text>
      <Text>{value}</Text>
    </View>
  );
}

function Photos({ listing }: { listing: Listing }) {
  const { t } = useTranslation();
  const { width } = useWindowDimensions();
  const photos = listing.photos ?? [];
  if (photos.length === 0) return null;
  const photoWidth = Math.min(width - spacing.xl * 2, 640);
  return (
    <ScrollView
      horizontal
      showsHorizontalScrollIndicator={false}
      contentContainerStyle={{ gap: spacing.sm }}
      accessibilityLabel={t('listing.photos', { count: photos.length })}
    >
      {photos.map((photo, index) => (
        <Image
          key={photo.id}
          source={{ uri: photo.displayUrl, cacheKey: `${photo.id}-display` }}
          placeholder={{ uri: photo.thumbnailUrl, cacheKey: `${photo.id}-thumbnail` }}
          style={{
            width: photoWidth,
            height: (photoWidth * (photo.height || 3)) / (photo.width || 4),
            maxHeight: 420,
            borderRadius: radius.lg,
          }}
          contentFit="cover"
          accessibilityLabel={t('listing.photoN', { n: index + 1, total: photos.length })}
        />
      ))}
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  fact: { gap: 2 },
});
