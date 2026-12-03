import { getTranslations } from 'next-intl/server';
import type { ReactNode } from 'react';
import type { components } from '@agriconnect/api-client';
import { Badge, Card, CardTitle } from '@/components/ui/card';
import { dateTime, statusTone } from '@/lib/format';

export type AccountDetailData = components['schemas']['UserDetail'];

/** Fiche d'un compte : identité, statut, rôles (fournis par `roles`) et historique des statuts. */
export async function AccountDetail({
  account,
  roles,
  actions,
  extra,
}: {
  account: AccountDetailData;
  roles: ReactNode;
  actions?: ReactNode;
  extra?: ReactNode;
}) {
  const [t, tCommon, tStatus, tVerif] = await Promise.all([
    getTranslations('Users'),
    getTranslations('Common'),
    getTranslations('AccountStatus'),
    getTranslations('VerificationStatus'),
  ]);
  const history = account.statusHistory ?? [];
  return (
    <div className="grid gap-4 lg:grid-cols-2">
      <Card>
        <CardTitle>{t('identity')}</CardTitle>
        <dl className="mt-3 grid grid-cols-[auto_1fr] gap-x-4 gap-y-2 text-sm">
          <dt className="text-muted-foreground">{t('phone')}</dt>
          <dd className="font-mono">{account.phone}</dd>
          <dt className="text-muted-foreground">{t('status')}</dt>
          <dd>
            {account.accountStatus ? (
              <Badge tone={statusTone(account.accountStatus)}>
                {tStatus(account.accountStatus)}
              </Badge>
            ) : null}
          </dd>
          <dt className="text-muted-foreground">{t('verification')}</dt>
          <dd>
            {account.verificationStatus ? tVerif(account.verificationStatus) : tCommon('none')}
          </dd>
          <dt className="text-muted-foreground">{t('phoneVerifiedAt')}</dt>
          <dd>{dateTime(account.phoneVerifiedAt, tCommon('none'))}</dd>
          <dt className="text-muted-foreground">{t('createdAt')}</dt>
          <dd>{dateTime(account.createdAt, tCommon('none'))}</dd>
          <dt className="text-muted-foreground">{t('lastLoginAt')}</dt>
          <dd>{dateTime(account.lastLoginAt, tCommon('never'))}</dd>
          <dt className="text-muted-foreground">{t('activeSessions')}</dt>
          <dd className="tabular-nums">{account.activeSessions ?? 0}</dd>
        </dl>
        {extra}
        {actions ? <div className="mt-4 flex flex-wrap gap-2">{actions}</div> : null}
      </Card>
      <Card>
        <CardTitle>{t('rolesTitle')}</CardTitle>
        <div className="mt-3">{roles}</div>
      </Card>
      <Card className="lg:col-span-2">
        <CardTitle>{t('history')}</CardTitle>
        {history.length === 0 ? (
          <p className="mt-3 text-sm text-muted-foreground">{t('historyEmpty')}</p>
        ) : (
          <ol className="mt-3 flex flex-col gap-3">
            {history.map((change, index) => (
              <li key={`${change.changedAt}-${index}`} className="border-l-2 pl-3 text-sm">
                <p>
                  {change.fromStatus ? tStatus(change.fromStatus) : ''} →{' '}
                  {change.toStatus ? tStatus(change.toStatus) : ''}{' '}
                  <span className="text-muted-foreground">
                    · {dateTime(change.changedAt, tCommon('none'))}
                    {change.changedBy
                      ? ` · ${t('changedBy', { name: change.changedByName ?? change.changedBy })}`
                      : ''}
                  </span>
                </p>
                <p className="mt-1 whitespace-pre-wrap">{change.reason}</p>
              </li>
            ))}
          </ol>
        )}
      </Card>
    </div>
  );
}
