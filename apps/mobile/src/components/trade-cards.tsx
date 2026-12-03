import { formatQuantity, formatXof } from '@agriconnect/shared';
import { Pressable, StyleSheet, View } from 'react-native';
import { useTranslation } from 'react-i18next';
import { Text } from '@/components/ui';
import type { CatalogLabels } from '@/lib/catalog';
import type { Negotiation, Order } from '@/lib/trade';
import { colors, radius, spacing } from '@/theme/tokens';

/** Résumé d'une négociation : produit, autre partie, dernière offre, à qui de répondre. */
export function NegotiationCard({
  negotiation,
  labels,
  onPress,
}: {
  negotiation: Negotiation;
  labels: CatalogLabels;
  onPress: () => void;
}) {
  const { t } = useTranslation();
  const unit = labels.unit(negotiation.unitCode);
  const offer = negotiation.lastOffer;
  const other = negotiation.viewerRole === 'BUYER' ? negotiation.seller : negotiation.buyer;
  const status =
    negotiation.status === 'OPEN'
      ? t(negotiation.yourTurn ? 'trade.yourTurn' : 'trade.theirTurn')
      : t(`trade.negotiationStatuses.${negotiation.status ?? 'OPEN'}`);
  const facts = [
    other?.displayName
      ? t(negotiation.viewerRole === 'BUYER' ? 'trade.withSeller' : 'trade.withBuyer', {
          name: other.displayName,
        })
      : null,
    offer
      ? t('trade.lastOffer', {
          quantity: formatQuantity(offer.quantity ?? '0'),
          unit,
          price: formatXof(offer.unitPriceXof ?? 0),
        })
      : null,
  ].filter((fact): fact is string => fact !== null);
  return (
    <SummaryCard
      title={labels.product(negotiation.productCode)}
      status={status}
      statusColor={negotiation.yourTurn ? colors.primary : colors.textMuted}
      facts={facts}
      onPress={onPress}
    />
  );
}

/** Résumé d'une commande : produit, quantité, total convenu, statut. */
export function OrderCard({
  order,
  labels,
  onPress,
}: {
  order: Order;
  labels: CatalogLabels;
  onPress: () => void;
}) {
  const { t } = useTranslation();
  const other = order.viewerRole === 'BUYER' ? order.seller : order.buyer;
  const facts = [
    `${formatQuantity(order.quantity ?? '0')} × ${labels.unit(order.unitCode)} · ${formatXof(order.totalXof ?? 0)}`,
    t('trade.order.payment', {
      status: t(`trade.paymentStatuses.${order.paymentStatus ?? 'NONE'}`),
    }),
    other?.displayName
      ? t(order.viewerRole === 'BUYER' ? 'trade.withSeller' : 'trade.withBuyer', {
          name: other.displayName,
        })
      : '',
  ].filter(Boolean);
  return (
    <SummaryCard
      title={labels.product(order.productCode)}
      status={t(`trade.orderStatuses.${order.status ?? 'CONFIRMED'}`)}
      statusColor={order.status === 'CANCELLED' ? colors.textMuted : colors.primary}
      facts={facts}
      onPress={onPress}
    />
  );
}

function SummaryCard({
  title,
  status,
  statusColor,
  facts,
  onPress,
}: {
  title: string;
  status: string;
  statusColor: string;
  facts: string[];
  onPress: () => void;
}) {
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={[title, status, ...facts].join('. ')}
      onPress={onPress}
      style={({ pressed }) => [styles.card, pressed && styles.pressed]}
    >
      <View style={styles.row}>
        <Text variant="bodyStrong" style={styles.title}>
          {title}
        </Text>
        <Text variant="small" color={statusColor}>
          {status}
        </Text>
      </View>
      {facts.map((fact) => (
        <Text key={fact} variant="small" color={colors.textMuted}>
          {fact}
        </Text>
      ))}
    </Pressable>
  );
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
