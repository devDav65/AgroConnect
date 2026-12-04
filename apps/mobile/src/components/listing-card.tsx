import { formatQuantity, formatXof } from '@agriconnect/shared';
import { Image } from 'expo-image';
import { Pressable, StyleSheet, View } from 'react-native';
import { useTranslation } from 'react-i18next';
import { Text } from '@/components/ui';
import { VerifiedBadge } from '@/components/verified-badge';
import type { CatalogLabels } from '@/lib/catalog';
import type { Listing } from '@/lib/listings';
import { colors, radius, spacing } from '@/theme/tokens';

const THUMBNAIL = 96;

/** Ligne d'une liste d'annonces : miniature, produit, quantité, prix demandé, lieu. */
export function ListingCard({
  listing,
  labels,
  onPress,
  footer,
}: {
  listing: Listing;
  labels: CatalogLabels;
  onPress: () => void;
  footer?: string;
}) {
  const { t } = useTranslation();
  const photo = listing.photos?.[0];
  const product = labels.product(listing.productCode);
  const unit = labels.unit(listing.unitCode);
  const quantity = `${formatQuantity(listing.quantity ?? '0')} × ${unit}`;
  const price = t('listing.pricePerUnit', { price: formatXof(listing.priceXof ?? 0), unit });
  const place = [listing.locality, labels.region(listing.regionCode)].filter(Boolean).join(', ');
  const distance =
    listing.distanceKm == null
      ? null
      : listing.distanceKm < 1
        ? t('listing.distanceUnder1')
        : t('listing.distanceKm', { km: listing.distanceKm });

  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={[
        product,
        quantity,
        price,
        place,
        distance,
        listing.seller?.verified ? t('trust.verifiedA11y') : null,
        footer,
      ]
        .filter(Boolean)
        .join('. ')}
      onPress={onPress}
      style={({ pressed }) => [styles.card, pressed && styles.pressed]}
    >
      {photo?.thumbnailUrl ? (
        <Image
          source={{ uri: photo.thumbnailUrl, cacheKey: `${photo.id}-thumbnail` }}
          style={styles.thumbnail}
          contentFit="cover"
          transition={0}
          accessible={false}
        />
      ) : (
        <View style={[styles.thumbnail, styles.placeholder]} />
      )}
      <View style={styles.body}>
        <Text variant="bodyStrong">{product}</Text>
        <Text>{quantity}</Text>
        <Text variant="bodyStrong" color={colors.primary}>
          {price}
        </Text>
        <Text variant="small" color={colors.textMuted}>
          {[place, distance].filter(Boolean).join(' · ')}
        </Text>
        {listing.seller?.verified ? <VerifiedBadge /> : null}
        {footer ? (
          <Text variant="small" color={colors.secondary}>
            {footer}
          </Text>
        ) : null}
      </View>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  card: {
    flexDirection: 'row',
    gap: spacing.md,
    padding: spacing.md,
    backgroundColor: colors.surface,
    borderRadius: radius.lg,
    borderWidth: 1,
    borderColor: colors.divider,
  },
  pressed: { opacity: 0.85 },
  thumbnail: { width: THUMBNAIL, height: THUMBNAIL, borderRadius: radius.md },
  placeholder: { backgroundColor: colors.secondarySoft },
  body: { flex: 1, gap: 2 },
});
