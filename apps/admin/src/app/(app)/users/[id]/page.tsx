import Link from 'next/link';
import { notFound } from 'next/navigation';
import { getTranslations } from 'next-intl/server';
import { Suspense } from 'react';
import { AccountDetail } from '@/components/account-detail';
import { Forbidden, PageHeader, ServerUnavailable } from '@/components/states';
import { UserRolesEditor, UserStatusActions } from '@/components/user-actions';
import { adminApi, getMe, problemCode } from '@/lib/admin-session';
import { date } from '@/lib/format';
import { uuidSchema } from '@/lib/mutation';
import { PERMISSIONS } from '@/lib/permissions';

async function UserDetail({ id }: { id: string }) {
  const me = await getMe();
  const permissions = me.permissions ?? [];
  if (!permissions.includes(PERMISSIONS.userRead)) return <Forbidden />;
  const tCommon = await getTranslations('Common');
  const { data, error, response } = await (
    await adminApi()
  ).GET('/api/v1/admin/users/{userId}', {
    params: { path: { userId: id } },
  });
  if (response.status === 404) notFound();
  if (!data) {
    problemCode(response, error);
    return <ServerUnavailable />;
  }
  return (
    <>
      <PageHeader title={data.displayName ?? ''} />
      <AccountDetail
        account={data}
        roles={
          <UserRolesEditor
            userId={id}
            canManage={permissions.includes(PERMISSIONS.userManageRoles)}
            roles={(data.roles ?? []).map((role) => ({
              ...role,
              grantedAtLabel: date(role.grantedAt, tCommon('none')),
            }))}
          />
        }
        actions={
          permissions.includes(PERMISSIONS.userSuspend) ? (
            <UserStatusActions
              userId={id}
              name={data.displayName ?? ''}
              status={data.accountStatus}
            />
          ) : null
        }
      />
    </>
  );
}

export default async function UserPage({ params }: PageProps<'/users/[id]'>) {
  const [{ id }, t] = await Promise.all([params, getTranslations('Users')]);
  if (!uuidSchema.safeParse(id).success) notFound();
  return (
    <>
      <Link href="/users" className="mb-4 inline-block text-sm underline underline-offset-4">
        ← {t('title')}
      </Link>
      <Suspense fallback={<div className="h-64 animate-pulse rounded-xl bg-muted" />}>
        <UserDetail id={id} />
      </Suspense>
    </>
  );
}
