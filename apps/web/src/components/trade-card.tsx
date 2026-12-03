import { catalogLabels, formatQuantity, formatXof } from '@agriconnect/shared';
import Link from 'next/link';
import { getLocale, getTranslations } from 'next-intl/server';
import type { Catalog } from '@/lib/listings';
import type { Negotiation, Order } from '@/lib/trade';

function Summary({
  href,
  title,
  status,
  highlight,
  facts,
}: {
  href: string;
  title: string;
  status: string;
  highlight: boolean;
  facts: string[];
}) {
  return (
    <li>
      <Link
        href={href}
        className="flex min-h-12 flex-col gap-1 rounded-2xl border bg-card p-4 hover:bg-accent focus-visible:ring-3 focus-visible:ring-ring/30 focus-visible:outline-none"
      >
        <span className="flex items-start justify-between gap-3">
          <span className="font-semibold">{title}</span>
          <span
            className={`shrink-0 text-sm font-medium ${highlight ? 'text-primary' : 'text-muted-foreground'}`}
          >
            {status}
          </span>
        </span>
        {facts.map((fact) => (
          <span key={fact} className="text-sm text-muted-foreground">
            {fact}
          </span>
        ))}
      </Link>
    </li>
  );
}

/** Liste de négociations : produit, autre partie, dernière offre, à qui de répondre. */
export async function NegotiationList({
  negotiations,
  catalog,
}: {
  negotiations: Negotiation[];
  catalog: Catalog | undefined;
}) {
  const [t, locale] = await Promise.all([getTranslations('Trade'), getLocale()]);
  const labels = catalogLabels(catalog, locale);
  return (
    <ul className="flex flex-col gap-3">
      {negotiations.map((negotiation) => {
        const unit = labels.unit(negotiation.unitCode);
        const offer = negotiation.lastOffer;
        const other = negotiation.viewerRole === 'BUYER' ? negotiation.seller : negotiation.buyer;
        const facts = [
          other?.displayName
            ? negotiation.viewerRole === 'BUYER'
              ? t('withSeller', { name: other.displayName })
              : t('withBuyer', { name: other.displayName })
            : null,
          offer
            ? t('lastOffer', {
                quantity: formatQuantity(offer.quantity ?? '0'),
                unit,
                price: formatXof(offer.unitPriceXof ?? 0),
              })
            : null,
        ].filter((fact): fact is string => fact !== null);
        return (
          <Summary
            key={negotiation.id}
            href={`/account/negotiations/${negotiation.id}`}
            title={labels.product(negotiation.productCode)}
            status={
              negotiation.status === 'OPEN'
                ? negotiation.yourTurn
                  ? t('yourTurn')
                  : t('theirTurn')
                : t(`negotiationStatuses.${negotiation.status ?? 'OPEN'}`)
            }
            highlight={negotiation.yourTurn === true}
            facts={facts}
          />
        );
      })}
    </ul>
  );
}

/** Liste de commandes : produit, quantité, total convenu, paiement, statut. */
export async function OrderList({
  orders,
  catalog,
}: {
  orders: Order[];
  catalog: Catalog | undefined;
}) {
  const [t, locale] = await Promise.all([getTranslations('Trade'), getLocale()]);
  const labels = catalogLabels(catalog, locale);
  return (
    <ul className="flex flex-col gap-3">
      {orders.map((order) => {
        const other = order.viewerRole === 'BUYER' ? order.seller : order.buyer;
        const facts = [
          `${formatQuantity(order.quantity ?? '0')} × ${labels.unit(order.unitCode)} · ${formatXof(order.totalXof ?? 0)}`,
          t('order.payment', { status: t(`paymentStatuses.${order.paymentStatus ?? 'NONE'}`) }),
          other?.displayName
            ? order.viewerRole === 'BUYER'
              ? t('withSeller', { name: other.displayName })
              : t('withBuyer', { name: other.displayName })
            : '',
        ].filter(Boolean);
        return (
          <Summary
            key={order.id}
            href={`/account/orders/${order.id}`}
            title={labels.product(order.productCode)}
            status={t(`orderStatuses.${order.status ?? 'CONFIRMED'}`)}
            highlight={order.status !== 'CANCELLED' && order.status !== 'COMPLETED'}
            facts={facts}
          />
        );
      })}
    </ul>
  );
}
