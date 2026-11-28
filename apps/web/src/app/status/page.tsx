import Link from 'next/link';
import { Suspense } from 'react';
import { getFormatter, getTranslations } from 'next-intl/server';
import { getBackendHealth } from '@/lib/backend-health';

const STATE_STYLES = {
  up: 'border-green-700 bg-green-50 text-green-900',
  down: 'border-amber-700 bg-amber-50 text-amber-900',
  unreachable: 'border-red-700 bg-red-50 text-red-900',
} as const;

async function HealthResult() {
  const [t, format, health] = await Promise.all([
    getTranslations('Status'),
    getFormatter(),
    getBackendHealth(),
  ]);
  return (
    <div role="status" className={`rounded-md border-l-4 p-4 ${STATE_STYLES[health.state]}`}>
      <p className="font-medium">{t(health.state)}</p>
      <p className="mt-1 text-sm">
        {t('checkedAt', {
          date: format.dateTime(new Date(health.checkedAt), {
            dateStyle: 'short',
            timeStyle: 'medium',
          }),
        })}
      </p>
    </div>
  );
}

async function Checking() {
  const t = await getTranslations('Status');
  return (
    <p role="status" aria-live="polite" className="text-muted-foreground">
      {t('checking')}
    </p>
  );
}

export default async function StatusPage() {
  const t = await getTranslations('Status');
  return (
    <main className="mx-auto flex w-full max-w-2xl flex-1 flex-col gap-6 p-6">
      <h1 className="text-2xl font-semibold">{t('title')}</h1>
      <Suspense fallback={<Checking />}>
        <HealthResult />
      </Suspense>
      <div className="flex gap-4">
        {/* Rechargement complet : nouvelle vérification côté serveur */}
        <a href="/status" className="underline underline-offset-4">
          {t('retry')}
        </a>
        <Link href="/" className="underline underline-offset-4">
          {t('back')}
        </Link>
      </div>
    </main>
  );
}
