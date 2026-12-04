import type { Metadata } from 'next';
import { notFound } from 'next/navigation';
import { getTranslations } from 'next-intl/server';
import { Card } from '@/components/ui/card';
import { isListingId } from '@/lib/listing-search';
import { DisputeForm } from './dispute-form';

export async function generateMetadata(): Promise<Metadata> {
  const t = await getTranslations('Dispute');
  return { title: t('newTitle') };
}

/** Ouvrir un litige sur une commande (`?orderId=`) ; le serveur vérifie droits et délai. */
export default async function NewDisputePage({ searchParams }: PageProps<'/account/disputes/new'>) {
  const [t, params] = await Promise.all([getTranslations('Dispute'), searchParams]);
  const orderId = typeof params.orderId === 'string' ? params.orderId : '';
  if (!isListingId(orderId)) notFound();
  return (
    <>
      <h1 className="text-2xl font-bold tracking-tight sm:text-3xl">{t('newTitle')}</h1>
      <Card className="flex flex-col gap-1">
        <h2 className="font-semibold">{t('mediationTitle')}</h2>
        <p className="text-muted-foreground">{t('mediation')}</p>
      </Card>
      <DisputeForm orderId={orderId} />
    </>
  );
}
