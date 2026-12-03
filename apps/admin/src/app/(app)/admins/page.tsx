import Link from 'next/link';
import { getTranslations } from 'next-intl/server';
import { Suspense } from 'react';
import { AccountTable } from '@/components/account-table';
import { CreateAdminDialog } from '@/components/admin-actions';
import { Pagination } from '@/components/pagination';
import { EmptyState, Forbidden, PageHeader, ServerUnavailable } from '@/components/states';
import { Input, Label, Select } from '@/components/ui/input';
import { adminApi, hasPermission, problemCode } from '@/lib/admin-session';
import { ACCOUNT_STATUSES, oneOf, pageNumber } from '@/lib/format';
import { PERMISSIONS } from '@/lib/permissions';
import { INTERNAL_ROLES } from '@/lib/schemas';

type Search = Record<string, string | string[] | undefined>;

function filtersOf(search: Search) {
  const q = typeof search.q === 'string' ? search.q.slice(0, 100) : undefined;
  return {
    q: q || undefined,
    role: oneOf(search.role, INTERNAL_ROLES),
    status: oneOf(search.status, ACCOUNT_STATUSES),
  };
}

async function Admins({ search }: { search: Search }) {
  if (!(await hasPermission(PERMISSIONS.adminUserManage))) return <Forbidden />;
  const [t, tUsers, tCommon, tRoles, tStatus] = await Promise.all([
    getTranslations('Admins'),
    getTranslations('Users'),
    getTranslations('Common'),
    getTranslations('Roles'),
    getTranslations('AccountStatus'),
  ]);
  const filters = filtersOf(search);
  const page = pageNumber(search.page);
  const { data, error, response } = await (
    await adminApi()
  ).GET('/api/v1/admin/admins', {
    params: { query: { ...filters, page, size: 20 } },
  });
  if (!data) {
    problemCode(response, error);
    return <ServerUnavailable />;
  }
  const items = data.items ?? [];
  return (
    <>
      <PageHeader title={t('title')} intro={t('intro')} actions={<CreateAdminDialog />} />
      <form
        method="get"
        action="/admins"
        role="search"
        className="mb-4 grid gap-3 rounded-xl border p-4 md:grid-cols-4"
      >
        <div className="flex flex-col gap-1.5 md:col-span-2">
          <Label htmlFor="q">{tUsers('searchLabel')}</Label>
          <Input id="q" name="q" type="search" defaultValue={filters.q} maxLength={100} />
        </div>
        <div className="flex flex-col gap-1.5">
          <Label htmlFor="role">{tUsers('role')}</Label>
          <Select id="role" name="role" defaultValue={filters.role ?? ''}>
            <option value="">{tCommon('all')}</option>
            {INTERNAL_ROLES.map((role) => (
              <option key={role} value={role}>
                {tRoles(role)}
              </option>
            ))}
          </Select>
        </div>
        <div className="flex flex-col gap-1.5">
          <Label htmlFor="status">{tUsers('status')}</Label>
          <Select id="status" name="status" defaultValue={filters.status ?? ''}>
            <option value="">{tCommon('all')}</option>
            {ACCOUNT_STATUSES.map((status) => (
              <option key={status} value={status}>
                {tStatus(status)}
              </option>
            ))}
          </Select>
        </div>
        <div className="flex gap-2 md:col-span-4">
          <button
            type="submit"
            className="inline-flex h-11 items-center rounded-lg bg-primary px-4 text-sm font-medium text-primary-foreground md:h-9"
          >
            {tCommon('search')}
          </button>
          <Link
            href="/admins"
            className="inline-flex h-11 items-center rounded-lg border px-4 text-sm md:h-9"
          >
            {tCommon('reset')}
          </Link>
        </div>
      </form>
      {items.length === 0 ? (
        <EmptyState>{t('empty')}</EmptyState>
      ) : (
        <AccountTable accounts={items} basePath="/admins" />
      )}
      <Pagination
        basePath="/admins"
        params={filters}
        page={data.page ?? page}
        totalPages={data.totalPages ?? 0}
        totalElements={data.totalElements ?? 0}
      />
    </>
  );
}

export default async function AdminsPage({ searchParams }: PageProps<'/admins'>) {
  const search = await searchParams;
  return (
    <Suspense
      key={JSON.stringify(search)}
      fallback={<div className="h-64 animate-pulse rounded-xl bg-muted" />}
    >
      <Admins search={search} />
    </Suspense>
  );
}
