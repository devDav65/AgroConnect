import {
  catalogLabels,
  formatDateLome,
  formatDateTimeLome,
  formatQuantity,
  formatXof,
  orderActions,
} from '@agriconnect/shared';
import type { Metadata } from 'next';
import Link from 'next/link';
import { notFound } from 'next/navigation';
import { getLocale, getTranslations } from 'next-intl/server';
import { ProblemText } from '@/components/problem-text';
import { ErrorState } from '@/components/states';
import { Alert } from '@/components/ui/alert';
import { Card } from '@/components/ui/card';
import { isListingId } from '@/lib/listing-search';
import { getCatalog } from '@/lib/listings';
import { getOrder } from '@/lib/trade';
import { OrderActions } from './order-actions';
import { PartyCard } from '@/components/party-card';
import { OrderDispute, OrderRating } from './order-trust';

export async function generateMetadata(): Promise<Metadata> {
  const t = await getTranslations('Trade');
  return { title: t('order.title') };
}

/**
 * Commande : prix convenu, paiement (hors plateforme, déclaré puis confirmé), historique et
 * actions possibles pour le lecteur.
 */
export default async function OrderPage({
  params,
  searchParams,
}: PageProps<'/account/orders/[id]'>) {
  const [{ id }, query] = await Promise.all([params, searchParams]);
  if (!isListingId(id)) notFound();
  const [t, locale, catalog, result] = await Promise.all([
    getTranslations('Trade'),
    getLocale(),
    getCatalog(),
    getOrder(id),
  ]);
  if (!result.ok) {
    if (result.problem.code === 'ORDER_NOT_FOUND') notFound();
    return (
      <ErrorState title={t('order.loadError')}>
        <ProblemText problem={result.problem} />
      </ErrorState>
    );
  }
  const order = result.data;
  const labels = catalogLabels(catalog, locale);
  const unit = labels.unit(order.unitCode);
  const role = order.viewerRole ?? 'BUYER';
  const status = order.status ?? 'CONFIRMED';
  const other = role === 'BUYER' ? order.seller : order.buyer;
  const who = (by: string | undefined) => (by === role ? t('you') : t(`roles.${by ?? 'BUYER'}`));
  const hint = t.has(`order.hints.${role}.${status}`) ? t(`order.hints.${role}.${status}`) : null;

  return (
    <>
      {query.created ? <Alert tone="success">{t('order.created')}</Alert> : null}
      <header>
        <h1 className="text-2xl font-bold tracking-tight sm:text-3xl">
          {labels.product(order.productCode)}
        </h1>
        <p className="font-semibold text-primary">{t(`orderStatuses.${status}`)}</p>
        {hint ? <p className="text-muted-foreground">{hint}</p> : null}
      </header>
      <Card>
        <p>{`${formatQuantity(order.quantity ?? '0')} × ${unit}`}</p>
        <p>{t('order.agreedPrice', { price: formatXof(order.unitPriceXof ?? 0), unit })}</p>
        <p className="text-xl font-bold">
          {t('offerTotal', { total: formatXof(order.totalXof ?? 0) })}
        </p>
        {order.deliveryDate ? (
          <p>{t('deliveryOn', { date: formatDateLome(order.deliveryDate) })}</p>
        ) : null}
      </Card>
      <PartyCard title={t(`roles.${role === 'BUYER' ? 'SELLER' : 'BUYER'}`)} party={other} />
      <Card>
        <p className="font-semibold">
          {t('order.payment', { status: t(`paymentStatuses.${order.paymentStatus ?? 'NONE'}`) })}
        </p>
        <p className="text-sm text-muted-foreground">{t('order.paymentNote')}</p>
      </Card>
      {status === 'CANCELLED' ? (
        <Card>
          <p className="font-semibold">{t('order.cancelledBy', { by: who(order.cancelledBy) })}</p>
          {order.cancelReason ? (
            <p className="whitespace-pre-line">« {order.cancelReason} »</p>
          ) : null}
        </Card>
      ) : null}
      <Card>
        <h2 className="font-semibold">{t('order.history')}</h2>
        <ol className="flex flex-col gap-1 text-sm">
          {(order.history ?? []).map((step) => (
            <li key={`${step.event}-${step.at}`}>
              {t(`order.events.${step.event ?? 'CONFIRMED'}`)} · {who(step.by)} ·{' '}
              {formatDateTimeLome(step.at ?? '')}
            </li>
          ))}
        </ol>
      </Card>
      <OrderRating order={order} />
      <OrderActions
        id={id}
        version={order.version ?? 0}
        actions={orderActions({ status, paymentStatus: order.paymentStatus ?? 'NONE' }, role)}
      />
      <Link
        href={`/account/negotiations/${order.negotiationId}`}
        className="w-fit underline underline-offset-4"
      >
        {t('order.viewNegotiation')}
      </Link>
      <OrderDispute order={order} />
    </>
  );
}
