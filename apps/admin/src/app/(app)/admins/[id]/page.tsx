import Link from 'next/link';
import { notFound } from 'next/navigation';
import { getTranslations } from 'next-intl/server';
import { Suspense } from 'react';
import { AccountDetail } from '@/components/account-detail';
import { AdminAccountActions } from '@/components/admin-actions';
import { Forbidden, PageHeader, ServerUnavailable } from '@/components/states';
import { Alert, Badge } from '@/components/ui/card';
import { adminApi, getMe, problemCode } from '@/lib/admin-session';
import { date } from '@/lib/format';
import { uuidSchema } from '@/lib/mutation';
import { PERMISSIONS } from '@/lib/permissions';

async function AdminDetail({ id }: { id: string }) {
  const me = await getMe();
  if (!(me.permissions ?? []).includes(PERMISSIONS.adminUserManage)) return <Forbidden />;
  const [t, tRoles, tUsers, tCommon] = await Promise.all([
    getTranslations('Admins'),
    getTranslations('Roles'),
    getTranslations('Users'),
    getTranslations('Common'),
  ]);
  const { data, error, response } = await (
    await adminApi()
  ).GET('/api/v1/admin/admins/{adminId}', {
    params: { path: { adminId: id } },
  });
  if (response.status === 404) notFound();
  if (!data) {
    problemCode(response, error);
    return <ServerUnavailable />;
  }
  const isSelf = data.id === me.id;
  const role = data.roles?.[0]?.role;
  return (
    <>
      <PageHeader title={data.displayName ?? ''} />
      <AccountDetail
        account={data}
        roles={
          <ul className="flex flex-col gap-2">
            {(data.roles ?? []).map((grant) =>
              grant.role ? (
                <li key={grant.role}>
                  <Badge>{tRoles(grant.role)}</Badge>{' '}
                  <span className="text-xs text-muted-foreground">
                    {tUsers('roleGrantedAt', { date: date(grant.grantedAt, tCommon('none')) })}
                  </span>
                </li>
              ) : null,
            )}
          </ul>
        }
        extra={
          <p className="mt-3 text-sm">
            <span className="text-muted-foreground">{t('mfa')} : </span>
            {data.mfaEnrolled ? (
              <Badge tone="success">{t('mfaEnrolled')}</Badge>
            ) : (
              <Badge tone="warning">{t('mfaPending')}</Badge>
            )}
          </p>
        }
        actions={
          isSelf ? (
            <Alert tone="info">{t('self')}</Alert>
          ) : (
            <AdminAccountActions
              adminId={id}
              name={data.displayName ?? ''}
              status={data.accountStatus}
              role={role}
            />
          )
        }
      />
    </>
  );
}

export default async function AdminPage({ params }: PageProps<'/admins/[id]'>) {
  const [{ id }, t] = await Promise.all([params, getTranslations('Admins')]);
  if (!uuidSchema.safeParse(id).success) notFound();
  return (
    <>
      <Link href="/admins" className="mb-4 inline-block text-sm underline underline-offset-4">
        ← {t('title')}
      </Link>
      <Suspense fallback={<div className="h-64 animate-pulse rounded-xl bg-muted" />}>
        <AdminDetail id={id} />
      </Suspense>
    </>
  );
}
