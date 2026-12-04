import type { ReportTargetType } from '@agriconnect/shared';
import type { Metadata } from 'next';
import { notFound } from 'next/navigation';
import { getTranslations } from 'next-intl/server';
import { ReportForm } from './report-form';

const TARGET_TYPES: readonly ReportTargetType[] = ['LISTING', 'MESSAGE', 'USER'];
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

export async function generateMetadata(): Promise<Metadata> {
  const t = await getTranslations('Report');
  return { title: t('screenTitle') };
}

/** Signaler une annonce, un message ou un compte (`?type=&id=`) ; connexion exigée. */
export default async function ReportPage({ searchParams }: PageProps<'/account/report'>) {
  const [t, params] = await Promise.all([getTranslations('Report'), searchParams]);
  const type = TARGET_TYPES.find((value) => value === params.type);
  const id = typeof params.id === 'string' && UUID.test(params.id) ? params.id : null;
  if (!type || !id) notFound();
  const subject = typeof params.subject === 'string' ? params.subject.slice(0, 120) : null;
  return (
    <>
      <header className="flex flex-col gap-1">
        <h1 className="text-2xl font-bold tracking-tight">{t(`titles.${type}`)}</h1>
        {subject ? <p className="font-semibold">{subject}</p> : null}
        <p className="text-muted-foreground">{t('intro')}</p>
      </header>
      <ReportForm targetType={type} targetId={id} />
    </>
  );
}
