import { getTranslations } from 'next-intl/server';
import { CatalogItemDialog } from '@/components/catalog-item-dialog';
import { CatalogTable } from '@/components/catalog-table';
import { EmptyState, Forbidden, ServerUnavailable } from '@/components/states';
import { adminApi, hasPermission, problemCode } from '@/lib/admin-session';
import { formatKgFactor, unitRow } from '@/lib/catalog';
import { PERMISSIONS } from '@/lib/permissions';

export default async function UnitsPage() {
  if (!(await hasPermission(PERMISSIONS.catalogManage))) return <Forbidden />;
  const t = await getTranslations('Catalog');
  const { data, error, response } = await (await adminApi()).GET('/api/v1/admin/catalog/units');
  if (!data) {
    problemCode(response, error);
    return <ServerUnavailable />;
  }
  return (
    <section aria-labelledby="units-title" className="flex flex-col gap-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h2 id="units-title" className="text-lg font-semibold">
          {t('units')}
        </h2>
        <CatalogItemDialog kind="unit" />
      </div>
      <p className="text-sm text-muted-foreground">{t('unitsIntro')}</p>
      {data.length === 0 ? (
        <EmptyState>{t('empty')}</EmptyState>
      ) : (
        <CatalogTable
          kind="unit"
          detailHeader={t('kgFactor')}
          rows={data.map((unit) => {
            const factor = formatKgFactor(unit.kgFactor);
            return unitRow(unit, factor ? t('kgValue', { factor }) : t('noConversion'));
          })}
        />
      )}
    </section>
  );
}
