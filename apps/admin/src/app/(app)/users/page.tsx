import Link from 'next/link';
import { getTranslations } from 'next-intl/server';
import { Suspense } from 'react';
import { AccountTable } from '@/components/account-table';
import { Pagination } from '@/components/pagination';
import { EmptyState, Forbidden, PageHeader, ServerUnavailable } from '@/components/states';
import { Input, Label, Select } from '@/components/ui/input';
import { adminApi, hasPermission, problemCode } from '@/lib/admin-session';
import {
  ACCOUNT_STATUSES,
  USER_ROLES,
  VERIFICATION_STATUSES,
  oneOf,
  pageNumber,
} from '@/lib/format';
import { PERMISSIONS } from '@/lib/permissions';

type Search = Record<string, string | string[] | undefined>;

function filtersOf(search: Search) {
  const q = typeof search.q === 'string' ? search.q.slice(0, 100) : undefined;
  return {
    q: q || undefined,
    role: oneOf(search.role, USER_ROLES),
    status: oneOf(search.status, ACCOUNT_STATUSES),
    verification: oneOf(search.verification, VERIFICATION_STATUSES),
  };
}

async function Filters({ search }: { search: Search }) {
  const [t, tCommon, tRoles, tStatus, tVerif] = await Promise.all([
    getTranslations('Users'),
    getTranslations('Common'),
    getTranslations('Roles'),
    getTranslations('AccountStatus'),
    getTranslations('VerificationStatus'),
  ]);
  const filters = filtersOf(search);
  return (
    <form
      method="get"
      action="/users"
      role="search"
      className="mb-4 grid gap-3 rounded-xl border p-4 md:grid-cols-6"
    >
      <div className="flex flex-col gap-1.5 md:col-span-2">
        <Label htmlFor="q">{t('searchLabel')}</Label>
        <Input
          id="q"
          name="q"
          type="search"
          defaultValue={filters.q}
          placeholder={t('searchPlaceholder')}
          maxLength={100}
        />
      </div>
      <div className="flex flex-col gap-1.5">
        <Label htmlFor="role">{t('role')}</Label>
        <Select id="role" name="role" defaultValue={filters.role ?? ''}>
          <option value="">{tCommon('all')}</option>
          {USER_ROLES.map((role) => (
            <option key={role} value={role}>
              {tRoles(role)}
            </option>
          ))}
        </Select>
      </div>
      <div className="flex flex-col gap-1.5">
        <Label htmlFor="status">{t('status')}</Label>
        <Select id="status" name="status" defaultValue={filters.status ?? ''}>
          <option value="">{tCommon('all')}</option>
          {ACCOUNT_STATUSES.map((status) => (
            <option key={status} value={status}>
              {tStatus(status)}
            </option>
          ))}
        </Select>
      </div>
      <div className="flex flex-col gap-1.5">
        <Label htmlFor="verification">{t('verification')}</Label>
        <Select id="verification" name="verification" defaultValue={filters.verification ?? ''}>
          <option value="">{tCommon('all')}</option>
          {VERIFICATION_STATUSES.map((status) => (
            <option key={status} value={status}>
              {tVerif(status)}
            </option>
          ))}
        </Select>
      </div>
      <div className="flex flex-col gap-1.5">
        <Label htmlFor="region">{t('regionSoon')}</Label>
        <Select id="region" disabled aria-disabled="true">
          <option>{tCommon('soon')}</option>
        </Select>
      </div>
      <div className="flex gap-2 md:col-span-6">
        <button
          type="submit"
          className="inline-flex h-11 items-center rounded-lg bg-primary px-4 text-sm font-medium text-primary-foreground md:h-9"
        >
          {tCommon('search')}
        </button>
        <Link
          href="/users"
          className="inline-flex h-11 items-center rounded-lg border px-4 text-sm md:h-9"
        >
          {tCommon('reset')}
        </Link>
      </div>
    </form>
  );
}

async function Results({ search }: { search: Search }) {
  if (!(await hasPermission(PERMISSIONS.userRead))) return <Forbidden />;
  const t = await getTranslations('Users');
  const filters = filtersOf(search);
  const page = pageNumber(search.page);
  const { data, error, response } = await (
    await adminApi()
  ).GET('/api/v1/admin/users', {
    params: { query: { ...filters, page, size: 20 } },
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
        <AccountTable accounts={items} basePath="/users" />
      )}
      <Pagination
        basePath="/users"
        params={filters}
        page={data.page ?? page}
        totalPages={data.totalPages ?? 0}
        totalElements={data.totalElements ?? 0}
      />
    </>
  );
}

export default async function UsersPage({ searchParams }: PageProps<'/users'>) {
  const [t, search] = await Promise.all([getTranslations('Users'), searchParams]);
  return (
    <>
      <PageHeader title={t('title')} />
      <Filters search={search} />
      <Suspense
        key={JSON.stringify(search)}
        fallback={<div className="h-64 animate-pulse rounded-xl bg-muted" />}
      >
        <Results search={search} />
      </Suspense>
    </>
  );
}
