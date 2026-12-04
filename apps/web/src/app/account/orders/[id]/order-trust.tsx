import { canOfferDispute, formatDateLome } from '@agriconnect/shared';
import Link from 'next/link';
import { getTranslations } from 'next-intl/server';
import { Card } from '@/components/ui/card';
import { getOrderRatings } from '@/lib/moderation';
import type { Order } from '@/lib/trade';
import { RatingForm } from './rating-form';

/**
 * Évaluation d'une commande terminée (notation à l'aveugle, ADR 0012) : publiée quand les deux
 * parties ont évalué, ou après 14 jours.
 */
export async function OrderRating({ order }: { order: Order }) {
  if (order.status !== 'COMPLETED' || !order.id) return null;
  const [t, ratings] = await Promise.all([getTranslations('Rating'), getOrderRatings(order.id)]);
  if (!ratings.ok) return null;
  const data = ratings.data;
  return (
    <Card className="flex flex-col gap-3">
      <h2 className="text-lg font-semibold">{t('title')}</h2>
      {data.mine ? (
        <RatingLine label={t('mine')} stars={data.mine.stars} comment={data.mine.comment} />
      ) : null}
      {data.theirs ? (
        <RatingLine label={t('theirs')} stars={data.theirs.stars} comment={data.theirs.comment} />
      ) : data.mine ? (
        <p className="text-sm text-muted-foreground">{t('theirsHidden')}</p>
      ) : null}
      {data.canRate ? (
        <RatingForm
          orderId={order.id}
          rateUntil={data.rateUntil ? formatDateLome(data.rateUntil) : ''}
        />
      ) : null}
      {!data.canRate && !data.mine ? (
        <p className="text-sm text-muted-foreground">{t('closed')}</p>
      ) : null}
    </Card>
  );
}

async function RatingLine({
  label,
  stars,
  comment,
}: {
  label: string;
  stars: number | undefined;
  comment: string | undefined;
}) {
  const t = await getTranslations('Rating');
  return (
    <div>
      <p className="text-sm text-muted-foreground">{label}</p>
      <p>{t('starsOutOf5', { count: stars ?? 0 })}</p>
      {comment ? <p className="whitespace-pre-line">« {comment} »</p> : null}
    </div>
  );
}

/** Litige : ouverture sur une commande non annulée, accès à mes litiges. */
export async function OrderDispute({ order }: { order: Order }) {
  if (!canOfferDispute(order) || !order.id) return null;
  const t = await getTranslations('Dispute');
  return (
    <Card className="flex flex-col gap-2">
      <h2 className="font-semibold">{t('problemTitle')}</h2>
      <p className="text-sm text-muted-foreground">{t('problemHint')}</p>
      <div className="flex flex-wrap gap-4">
        <Link
          href={`/account/disputes/new?orderId=${order.id}`}
          className="underline underline-offset-4"
        >
          {t('open')}
        </Link>
        <Link href="/account/disputes" className="underline underline-offset-4">
          {t('mine')}
        </Link>
      </div>
    </Card>
  );
}
