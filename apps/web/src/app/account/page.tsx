import { formatDateLome, formatTgPhone } from '@agriconnect/shared';
import type { Metadata } from 'next';
import { getTranslations } from 'next-intl/server';
import { ErrorState } from '@/components/states';
import { Card, CardTitle } from '@/components/ui/card';
import { getMe } from '@/lib/account';
import { ProblemText } from '@/components/problem-text';
import { EditNameForm } from './edit-name-form';

export async function generateMetadata(): Promise<Metadata> {
  const t = await getTranslations('Account');
  return { title: t('title') };
}

export default async function AccountPage() {
  const [t, tRoles, me] = await Promise.all([
    getTranslations('Account'),
    getTranslations('Roles'),
    getMe(),
  ]);
  if (!me.ok) {
    return (
      <ErrorState title={t('loadError')}>
        <ProblemText problem={me.problem} />
      </ErrorState>
    );
  }
  const user = me.data;
  return (
    <>
      <header>
        <h1 className="text-2xl font-bold tracking-tight sm:text-3xl">{user.displayName}</h1>
        {user.createdAt ? (
          <p className="text-muted-foreground">
            {t('memberSince', { date: formatDateLome(user.createdAt) })}
          </p>
        ) : null}
      </header>
      <Card>
        <dl className="grid gap-4 sm:grid-cols-2">
          <div>
            <dt className="text-sm text-muted-foreground">{t('phone')}</dt>
            <dd className="font-medium">{user.phone ? formatTgPhone(user.phone) : ''}</dd>
          </div>
          <div>
            <dt className="text-sm text-muted-foreground">{t('roles')}</dt>
            <dd className="font-medium">
              {(user.roles ?? []).map((role) => tRoles(role)).join(', ')}
            </dd>
          </div>
        </dl>
      </Card>
      <Card>
        <CardTitle className="mb-4">{t('editName')}</CardTitle>
        <EditNameForm initial={user.displayName ?? ''} />
      </Card>
    </>
  );
}
