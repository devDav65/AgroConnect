import { getTranslations } from 'next-intl/server';

export default async function LoginLayout({ children }: LayoutProps<'/login'>) {
  const t = await getTranslations('Login');
  return (
    <main id="main" className="flex flex-1 items-center justify-center bg-muted/40 p-4">
      <div className="w-full max-w-md rounded-xl border bg-background p-6 shadow-sm sm:p-8">
        <p className="text-sm font-medium text-muted-foreground">AgriConnect — {t('subtitle')}</p>
        {children}
      </div>
    </main>
  );
}
