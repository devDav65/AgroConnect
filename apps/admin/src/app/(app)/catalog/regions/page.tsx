import { getTranslations } from 'next-intl/server';
import { Forbidden, ServerUnavailable } from '@/components/states';
import { adminApi, hasPermission, problemCode } from '@/lib/admin-session';
import { PERMISSIONS } from '@/lib/permissions';

/** Régions : données officielles, lecture seule (ADR 0006). */
export default async function RegionsPage() {
  if (!(await hasPermission(PERMISSIONS.catalogManage))) return <Forbidden />;
  const t = await getTranslations('Catalog');
  const { data, error, response } = await (await adminApi()).GET('/api/v1/catalog');
  if (!data) {
    problemCode(response, error);
    return <ServerUnavailable />;
  }
  return (
    <section aria-labelledby="regions-title" className="flex flex-col gap-4">
      <h2 id="regions-title" className="text-lg font-semibold">
        {t('regions')}
      </h2>
      <p className="text-sm text-muted-foreground">{t('regionsIntro')}</p>
      <ul className="grid gap-2 sm:grid-cols-2 lg:grid-cols-3">
        {(data.regions ?? []).map((region) => (
          <li key={region.code} className="rounded-lg border px-4 py-3">
            <span className="font-medium">{region.names?.fr}</span>{' '}
            <span className="font-mono text-xs text-muted-foreground">{region.code}</span>
          </li>
        ))}
      </ul>
    </section>
  );
}
