import Link from 'next/link';
import { getTranslations } from 'next-intl/server';
import { buttonVariants } from '@/components/ui/button';

export default async function HomePage() {
  const t = await getTranslations('Home');
  return (
    <main className="mx-auto flex w-full max-w-3xl flex-1 flex-col justify-center gap-6 px-4 py-12">
      <h1 className="text-3xl font-bold tracking-tight sm:text-4xl">{t('title')}</h1>
      <p className="text-xl text-secondary-foreground">{t('tagline')}</p>
      <p className="text-lg text-muted-foreground">{t('intro')}</p>
      <div className="flex flex-col gap-3 sm:flex-row">
        <Link href="/register" className={buttonVariants({ size: 'lg' })}>
          {t('register')}
        </Link>
        <Link href="/login" className={buttonVariants({ size: 'lg', variant: 'outline' })}>
          {t('login')}
        </Link>
      </div>
      <Link href="/status" className="w-fit text-sm underline underline-offset-4">
        {t('statusLink')}
      </Link>
    </main>
  );
}
