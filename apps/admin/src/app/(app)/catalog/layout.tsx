import { getTranslations } from 'next-intl/server';
import { CatalogTabs } from '@/components/catalog-tabs';

export default async function CatalogLayout({ children }: LayoutProps<'/catalog'>) {
  const t = await getTranslations('Catalog');
  return (
    <>
      <header className="mb-4">
        <h1 className="text-2xl font-semibold tracking-tight">{t('title')}</h1>
        <p className="mt-1 text-sm text-muted-foreground">{t('intro')}</p>
      </header>
      <CatalogTabs />
      {children}
    </>
  );
}
