import Link from 'next/link';
import { getTranslations } from 'next-intl/server';
import { Suspense } from 'react';
import { Pagination } from '@/components/pagination';
import { EmptyState, Forbidden, PageHeader, ServerUnavailable } from '@/components/states';
import { Input, Label } from '@/components/ui/input';
import { adminApi, hasPermission, problemCode } from '@/lib/admin-session';
import { dateTime, pageNumber } from '@/lib/format';
import { uuidSchema } from '@/lib/mutation';
import { PERMISSIONS } from '@/lib/permissions';

type Search = Record<string, string | string[] | undefined>;

const CODE = /^[A-Z][A-Z_]{0,63}$/;
const DAY = /^\d{4}-\d{2}-\d{2}$/;

/** Filtres de l'URL ; les valeurs invalides sont ignorées. Dates : journées entières à Lomé (UTC). */
function filtersOf(search: Search) {
  const text = (key: string) =>
    typeof search[key] === 'string' ? (search[key] as string).trim() : '';
  const uuid = (key: string) => (uuidSchema.safeParse(text(key)).success ? text(key) : undefined);
  const code = (key: string) => (CODE.test(text(key)) ? text(key) : undefined);
  const day = (key: string) =>
    DAY.test(text(key)) && !Number.isNaN(Date.parse(`${text(key)}T00:00:00Z`))
      ? text(key)
      : undefined;
  return {
    actorId: uuid('actorId'),
    action: code('action'),
    targetType: code('targetType'),
    targetId: uuid('targetId'),
    from: day('from'),
    to: day('to'),
  };
}

function toQuery(filters: ReturnType<typeof filtersOf>) {
  const nextDay = (dayValue: string) =>
    new Date(Date.parse(`${dayValue}T00:00:00Z`) + 86_400_000).toISOString();
  return {
    actorId: filters.actorId,
    action: filters.action,
    targetType: filters.targetType,
    targetId: filters.targetId,
    from: filters.from ? `${filters.from}T00:00:00Z` : undefined,
    to: filters.to ? nextDay(filters.to) : undefined,
  };
}

function Json({ value }: { value: unknown }) {
  return (
    <pre className="overflow-x-auto rounded bg-muted p-2 text-xs whitespace-pre-wrap">
      {JSON.stringify(value, null, 2)}
    </pre>
  );
}

async function Entries({ search }: { search: Search }) {
  if (!(await hasPermission(PERMISSIONS.auditRead))) return <Forbidden />;
  const [t, tCommon] = await Promise.all([getTranslations('Audit'), getTranslations('Common')]);
  const filters = filtersOf(search);
  const page = pageNumber(search.page);
  const { data, error, response } = await (
    await adminApi()
  ).GET('/api/v1/admin/audit-logs', {
    params: { query: { ...toQuery(filters), page, size: 50 } },
  });
  if (!data) {
    problemCode(response, error);
    return <ServerUnavailable />;
  }
  const items = data.items ?? [];
  return (
    <>
      {items.length === 0 ? (
        <EmptyState>{t('empty')}</EmptyState>
      ) : (
        <div className="overflow-x-auto rounded-xl border">
          <table className="w-full text-sm">
            <thead className="bg-muted/50 text-left">
              <tr>
                <th scope="col" className="px-3 py-2 font-medium">
                  {t('when')}
                </th>
                <th scope="col" className="px-3 py-2 font-medium">
                  {t('who')}
                </th>
                <th scope="col" className="px-3 py-2 font-medium">
                  {t('what')}
                </th>
                <th scope="col" className="px-3 py-2 font-medium">
                  {t('target')}
                </th>
                <th scope="col" className="px-3 py-2 font-medium">
                  {t('ip')}
                </th>
                <th scope="col" className="px-3 py-2 font-medium">
                  {t('details')}
                </th>
              </tr>
            </thead>
            <tbody>
              {items.map((entry) => (
                <tr key={entry.id} className="border-t align-top">
                  <td className="px-3 py-2 whitespace-nowrap">
                    {dateTime(entry.occurredAt, tCommon('none'))}
                  </td>
                  <td className="px-3 py-2">
                    {entry.actorId ? (
                      <Link
                        className="underline-offset-4 hover:underline"
                        href={`/audit?actorId=${entry.actorId}`}
                      >
                        {entry.actorName ?? t('unknownActor')}
                      </Link>
                    ) : (
                      t('system')
                    )}
                  </td>
                  <td className="px-3 py-2 font-mono text-xs">{entry.action}</td>
                  <td className="px-3 py-2 font-mono text-xs">
                    {entry.targetId ? (
                      <Link
                        className="underline-offset-4 hover:underline"
                        href={`/audit?targetId=${entry.targetId}`}
                      >
                        {entry.targetType} {entry.targetId.slice(0, 8)}…
                      </Link>
                    ) : (
                      tCommon('none')
                    )}
                  </td>
                  <td className="px-3 py-2 font-mono text-xs">
                    {entry.ipAddress ?? tCommon('none')}
                  </td>
                  <td className="px-3 py-2">
                    {entry.before || entry.after ? (
                      <details>
                        <summary className="cursor-pointer">{t('details')}</summary>
                        {entry.before ? (
                          <>
                            <p className="mt-2 text-xs font-medium">{t('before')}</p>
                            <Json value={entry.before} />
                          </>
                        ) : null}
                        {entry.after ? (
                          <>
                            <p className="mt-2 text-xs font-medium">{t('after')}</p>
                            <Json value={entry.after} />
                          </>
                        ) : null}
                      </details>
                    ) : (
                      tCommon('none')
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      <Pagination
        basePath="/audit"
        params={filters}
        page={data.page ?? page}
        totalPages={data.totalPages ?? 0}
        totalElements={data.totalElements ?? 0}
      />
    </>
  );
}

export default async function AuditPage({ searchParams }: PageProps<'/audit'>) {
  const [t, tCommon, search] = await Promise.all([
    getTranslations('Audit'),
    getTranslations('Common'),
    searchParams,
  ]);
  const filters = filtersOf(search);
  const field = (name: keyof typeof filters, label: string, props: Record<string, string> = {}) => (
    <div className="flex flex-col gap-1.5">
      <Label htmlFor={name}>{label}</Label>
      <Input id={name} name={name} defaultValue={filters[name]} {...props} />
    </div>
  );
  return (
    <>
      <PageHeader title={t('title')} intro={t('intro')} />
      <form
        method="get"
        action="/audit"
        role="search"
        className="mb-4 grid gap-3 rounded-xl border p-4 md:grid-cols-3"
      >
        {field('action', t('action'), { placeholder: t('actionPlaceholder') })}
        {field('targetType', t('targetType'), { placeholder: 'USER' })}
        {field('actorId', t('actor'))}
        {field('targetId', t('targetId'))}
        {field('from', t('from'), { type: 'date' })}
        {field('to', t('to'), { type: 'date' })}
        <div className="flex gap-2 md:col-span-3">
          <button
            type="submit"
            className="inline-flex h-11 items-center rounded-lg bg-primary px-4 text-sm font-medium text-primary-foreground md:h-9"
          >
            {tCommon('search')}
          </button>
          <Link
            href="/audit"
            className="inline-flex h-11 items-center rounded-lg border px-4 text-sm md:h-9"
          >
            {tCommon('reset')}
          </Link>
        </div>
      </form>
      <Suspense
        key={JSON.stringify(search)}
        fallback={<div className="h-64 animate-pulse rounded-xl bg-muted" />}
      >
        <Entries search={search} />
      </Suspense>
    </>
  );
}
