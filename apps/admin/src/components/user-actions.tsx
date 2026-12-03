'use client';

import { useTranslations } from 'next-intl';
import { useState, useTransition } from 'react';
import { Button } from '@/components/ui/button';
import { Alert, Badge } from '@/components/ui/card';
import { Label, Select } from '@/components/ui/input';
import { ConfirmAction } from '@/components/reason-dialog';
import { changeUserRoleAction, changeUserStatusAction } from '@/app/(app)/users/actions';
import { USER_ROLES } from '@/lib/format';
import { useActionError } from '@/lib/use-action-error';

export function UserStatusActions({
  userId,
  name,
  status,
}: {
  userId: string;
  name: string;
  status?: string;
}) {
  const t = useTranslations('Users');
  if (status === 'ACTIVE') {
    return (
      <ConfirmAction
        destructive
        label={t('suspend')}
        title={t('suspendTitle', { name })}
        description={t('suspendDescription')}
        action={(reason) => changeUserStatusAction(userId, 'suspension', { reason })}
      />
    );
  }
  if (status === 'SUSPENDED') {
    return (
      <ConfirmAction
        label={t('reactivate')}
        title={t('reactivateTitle', { name })}
        description={t('reactivateDescription')}
        action={(reason) => changeUserStatusAction(userId, 'reactivation', { reason })}
      />
    );
  }
  return null;
}

export function UserRolesEditor({
  userId,
  roles,
  canManage,
}: {
  userId: string;
  roles: { role?: string; grantedAt?: string; grantedAtLabel: string }[];
  canManage: boolean;
}) {
  const t = useTranslations('Users');
  const tRoles = useTranslations('Roles');
  const tCommon = useTranslations('Common');
  const toMessage = useActionError();
  const [error, setError] = useState<string | null>(null);
  const [pending, startTransition] = useTransition();
  const current = new Set(roles.map((r) => r.role));
  const available = USER_ROLES.filter((role) => !current.has(role));

  const run = (role: string, operation: 'grant' | 'revoke') =>
    startTransition(async () => {
      setError(null);
      try {
        const result = await changeUserRoleAction(userId, role, operation);
        if (!result.ok) setError(toMessage(result));
      } catch {
        setError(tCommon('offline'));
      }
    });

  return (
    <div className="flex flex-col gap-3">
      {error ? <Alert>{error}</Alert> : null}
      <ul className="flex flex-col gap-2">
        {roles.map(({ role, grantedAtLabel }) =>
          role ? (
            <li key={role} className="flex flex-wrap items-center justify-between gap-2">
              <span>
                <Badge>{tRoles(role)}</Badge>{' '}
                <span className="text-xs text-muted-foreground">
                  {t('roleGrantedAt', { date: grantedAtLabel })}
                </span>
              </span>
              {canManage && roles.length > 1 ? (
                <Button
                  variant="ghost"
                  size="sm"
                  className="h-11 md:h-7"
                  disabled={pending}
                  aria-label={t('removeRole', { role: tRoles(role) })}
                  onClick={() => run(role, 'revoke')}
                >
                  {t('remove')}
                </Button>
              ) : null}
            </li>
          ) : null,
        )}
      </ul>
      {canManage && available.length > 0 ? (
        <form
          className="flex flex-wrap items-end gap-2"
          onSubmit={(event) => {
            event.preventDefault();
            const role = new FormData(event.currentTarget).get('role');
            if (typeof role === 'string') run(role, 'grant');
          }}
        >
          <div className="flex flex-col gap-1.5">
            <Label htmlFor="add-role">{t('addRole')}</Label>
            <Select id="add-role" name="role">
              {available.map((role) => (
                <option key={role} value={role}>
                  {tRoles(role)}
                </option>
              ))}
            </Select>
          </div>
          <Button type="submit" disabled={pending} className="h-11 md:h-9">
            {t('addRoleSubmit')}
          </Button>
        </form>
      ) : null}
    </div>
  );
}
