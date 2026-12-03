import { formatDateLome, formatQuantity, formatXof } from '@agriconnect/shared';
import type { TFunction } from 'i18next';
import { Pressable, StyleSheet, View } from 'react-native';
import { useTranslation } from 'react-i18next';
import { Text } from '@/components/ui';
import type { CatalogLabels } from '@/lib/catalog';
import type { PurchaseRequest } from '@/lib/purchase-requests';
import { colors, radius, spacing } from '@/theme/tokens';

/** Résumé d'une demande d'achat : produit, quantité, prix proposé, date souhaitée, statut. */
export function PurchaseRequestCard({
  request,
  labels,
  onPress,
}: {
  request: PurchaseRequest;
  labels: CatalogLabels;
  onPress: () => void;
}) {
  const { t } = useTranslation();
  const lines = requestLines(request, labels, t);
  const status = t(`purchaseRequest.statuses.${request.status ?? 'PENDING'}`);
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={[lines.title, ...lines.facts, status].join('. ')}
      onPress={onPress}
      style={({ pressed }) => [styles.card, pressed && styles.pressed]}
    >
      <View style={styles.row}>
        <Text variant="bodyStrong" style={styles.title}>
          {lines.title}
        </Text>
        <Text variant="small" color={statusColor(request.status)}>
          {status}
        </Text>
      </View>
      {lines.facts.map((fact) => (
        <Text key={fact} variant="small" color={colors.textMuted}>
          {fact}
        </Text>
      ))}
    </Pressable>
  );
}

/** Textes d'une demande, partagés par la carte et la fiche. */
export function requestLines(request: PurchaseRequest, labels: CatalogLabels, t: TFunction) {
  const unit = labels.unit(request.unitCode);
  const facts = [`${formatQuantity(request.quantity ?? '0')} × ${unit}`];
  if (request.proposedPriceXof != null) {
    facts.push(
      t('purchaseRequest.proposedPrice', { price: formatXof(request.proposedPriceXof), unit }),
    );
  }
  if (request.neededBy) {
    facts.push(t('purchaseRequest.neededBy', { date: formatDateLome(request.neededBy) }));
  }
  if (request.regionCode) {
    facts.push(t('purchaseRequest.region', { region: labels.region(request.regionCode) }));
  }
  const other = request.viewerRole === 'BUYER' ? request.seller : request.buyer;
  if (other?.displayName) {
    facts.push(
      t(request.viewerRole === 'BUYER' ? 'purchaseRequest.toSeller' : 'purchaseRequest.fromBuyer', {
        name: other.displayName,
      }),
    );
  }
  return {
    title: `${request.kind === 'OPEN' ? `${t('purchaseRequest.need')} · ` : ''}${labels.product(request.productCode)}`,
    facts,
  };
}

function statusColor(status: PurchaseRequest['status']) {
  switch (status) {
    case 'ACCEPTED':
      return colors.success;
    case 'PENDING':
    case 'OPEN':
      return colors.primary;
    default:
      return colors.textMuted;
  }
}

const styles = StyleSheet.create({
  card: {
    gap: spacing.xs,
    padding: spacing.md,
    borderRadius: radius.lg,
    backgroundColor: colors.surface,
    borderWidth: 1,
    borderColor: colors.border,
    minHeight: 48,
  },
  pressed: { opacity: 0.85 },
  row: { flexDirection: 'row', justifyContent: 'space-between', gap: spacing.sm },
  title: { flexShrink: 1 },
});
