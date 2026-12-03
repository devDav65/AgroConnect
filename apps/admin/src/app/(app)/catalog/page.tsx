import { getTranslations } from 'next-intl/server';
import { CatalogItemDialog } from '@/components/catalog-item-dialog';
import { CatalogTable } from '@/components/catalog-table';
import { EmptyState, Forbidden, ServerUnavailable } from '@/components/states';
import { adminApi, hasPermission, problemCode } from '@/lib/admin-session';
import { categoryRow } from '@/lib/catalog';
import { PERMISSIONS } from '@/lib/permissions';

export default async function CategoriesPage() {
  if (!(await hasPermission(PERMISSIONS.catalogManage))) return <Forbidden />;
  const t = await getTranslations('Catalog');
  const { data, error, response } = await (
    await adminApi()
  ).GET('/api/v1/admin/catalog/categories');
  if (!data) {
    problemCode(response, error);
    return <ServerUnavailable />;
  }
  return (
    <section aria-labelledby="categories-title" className="flex flex-col gap-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h2 id="categories-title" className="text-lg font-semibold">
          {t('categories')}
        </h2>
        <CatalogItemDialog kind="category" />
      </div>
      {data.length === 0 ? (
        <EmptyState>{t('empty')}</EmptyState>
      ) : (
        <CatalogTable
          kind="category"
          detailHeader={t('productCount')}
          rows={data.map((category) =>
            categoryRow(category, t('products_count', { count: category.productCount ?? 0 })),
          )}
        />
      )}
    </section>
  );
}
