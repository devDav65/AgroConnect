import { catalogLabels, formatDateLome, formatQuantity, formatXof } from '@agriconnect/shared';
import Link from 'next/link';
import { getLocale, getTranslations } from 'next-intl/server';
import type { Catalog } from '@/lib/listings';
import type { PurchaseRequest } from '@/lib/purchase-requests';

/** Textes d'une demande : titre et faits (quantité, prix proposé, date, région, autre partie). */
export async function requestText(request: PurchaseRequest, catalog: Catalog | undefined) {
  const [t, locale] = await Promise.all([getTranslations('Requests'), getLocale()]);
  const labels = catalogLabels(catalog, locale);
  const unit = labels.unit(request.unitCode);
  const facts = [`${formatQuantity(request.quantity ?? '0')} × ${unit}`];
  if (request.proposedPriceXof != null) {
    facts.push(t('proposedPrice', { price: formatXof(request.proposedPriceXof), unit }));
  }
  if (request.neededBy) facts.push(t('neededBy', { date: formatDateLome(request.neededBy) }));
  if (request.regionCode) facts.push(t('region', { region: labels.region(request.regionCode) }));
  const other = request.viewerRole === 'BUYER' ? request.seller : request.buyer;
  if (other?.displayName) {
    facts.push(
      request.viewerRole === 'BUYER'
        ? t('toSeller', { name: other.displayName })
        : t('fromBuyer', { name: other.displayName }),
    );
  }
  const product = labels.product(request.productCode);
  return {
    title: request.kind === 'OPEN' ? `${t('need')} · ${product}` : product,
    status: t(`statuses.${request.status ?? 'PENDING'}`),
    facts,
  };
}

export async function RequestCard({
  request,
  catalog,
}: {
  request: PurchaseRequest;
  catalog: Catalog | undefined;
}) {
  const text = await requestText(request, catalog);
  return (
    <li>
      <Link
        href={`/account/requests/${request.id}`}
        className="flex min-h-12 flex-col gap-1 rounded-2xl border bg-card p-4 hover:bg-accent focus-visible:ring-3 focus-visible:ring-ring/30 focus-visible:outline-none"
      >
        <span className="flex items-start justify-between gap-3">
          <span className="font-semibold">{text.title}</span>
          <span className="shrink-0 text-sm font-medium text-primary">{text.status}</span>
        </span>
        {text.facts.map((fact) => (
          <span key={fact} className="text-sm text-muted-foreground">
            {fact}
          </span>
        ))}
      </Link>
    </li>
  );
}

export async function RequestList({
  requests,
  catalog,
}: {
  requests: PurchaseRequest[];
  catalog: Catalog | undefined;
}) {
  return (
    <ul className="flex flex-col gap-3">
      {requests.map((request) => (
        <RequestCard key={request.id} request={request} catalog={catalog} />
      ))}
    </ul>
  );
}
