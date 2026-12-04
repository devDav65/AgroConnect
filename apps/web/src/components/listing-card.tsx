import { formatQuantity, formatXof, type CatalogLabels } from '@agriconnect/shared';
import Link from 'next/link';
import { getTranslations } from 'next-intl/server';
import { VerifiedBadge } from '@/components/verified-badge';
import type { Listing } from '@/lib/listings';

/** Carte d'annonce : miniature, produit, quantité, prix demandé, lieu. */
export async function ListingCard({
  listing,
  labels,
}: {
  listing: Listing;
  labels: CatalogLabels;
}) {
  const t = await getTranslations('Listings');
  const photo = listing.photos?.[0];
  const product = labels.product(listing.productCode);
  const unit = labels.unit(listing.unitCode);
  const place = [listing.locality, labels.region(listing.regionCode)].filter(Boolean).join(', ');
  return (
    <li>
      <Link
        href={`/annonces/${listing.id}`}
        className="flex h-full gap-3 rounded-2xl border bg-card p-3 hover:border-primary focus-visible:ring-3 focus-visible:ring-ring/30 focus-visible:outline-none sm:flex-col"
      >
        {photo?.thumbnailUrl ? (
          // Miniature déjà réduite par le serveur (320 px) ; URL signée de courte durée.
          // eslint-disable-next-line @next/next/no-img-element
          <img
            src={photo.thumbnailUrl}
            alt=""
            width={320}
            height={240}
            loading="lazy"
            className="size-24 shrink-0 rounded-xl bg-muted object-cover sm:aspect-[4/3] sm:h-auto sm:w-full"
          />
        ) : (
          <div
            aria-hidden
            className="size-24 shrink-0 rounded-xl bg-muted sm:aspect-[4/3] sm:h-auto sm:w-full"
          />
        )}
        <div className="flex flex-col gap-0.5">
          <h2 className="text-lg font-semibold">{product}</h2>
          <p>{`${formatQuantity(listing.quantity ?? '0')} × ${unit}`}</p>
          <p className="font-semibold text-primary">
            {t('pricePerUnit', { price: formatXof(listing.priceXof ?? 0), unit })}
          </p>
          <p className="text-sm text-muted-foreground">{place}</p>
          {listing.seller?.verified ? <VerifiedBadge /> : null}
        </div>
      </Link>
    </li>
  );
}
