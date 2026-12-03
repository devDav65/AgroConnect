import Link from 'next/link';
import { getTranslations } from 'next-intl/server';

export default async function NotFound() {
  const t = await getTranslations('Common');
  return (
    <div className="max-w-lg rounded-lg border p-6">
      <h1 className="text-xl font-semibold">{t('notFoundTitle')}</h1>
      <p className="mt-2 text-sm text-muted-foreground">{t('notFoundBody')}</p>
      <Link href="/" className="mt-4 inline-block underline underline-offset-4">
        {t('back')}
      </Link>
    </div>
  );
}
