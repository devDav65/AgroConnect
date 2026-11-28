import Link from 'next/link';
import { getTranslations } from 'next-intl/server';

export default async function HomePage() {
  const t = await getTranslations('Home');
  return (
    <main className="mx-auto flex w-full max-w-2xl flex-1 flex-col justify-center gap-6 p-6">
      <h1 className="text-3xl font-semibold tracking-tight">{t('title')}</h1>
      <p className="text-lg text-muted-foreground">{t('tagline')}</p>
      <Link
        href="/status"
        className="w-fit rounded-md underline underline-offset-4 focus-visible:outline-2 focus-visible:outline-offset-2"
      >
        {t('statusLink')}
      </Link>
    </main>
  );
}
