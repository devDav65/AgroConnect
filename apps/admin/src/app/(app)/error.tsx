'use client';

import { useTranslations } from 'next-intl';

export default function ErrorPage({
  reset,
}: {
  error: Error & { digest?: string };
  reset: () => void;
}) {
  const t = useTranslations('Common');
  return (
    <div role="alert" className="max-w-lg rounded-lg border border-red-300 p-6">
      <h1 className="text-xl font-semibold">{t('errorTitle')}</h1>
      <p className="mt-2 text-sm text-muted-foreground">{t('errorBody')}</p>
      <button
        type="button"
        onClick={reset}
        className="mt-4 inline-flex h-11 items-center rounded-lg border px-4 text-sm"
      >
        {t('retry')}
      </button>
    </div>
  );
}
