import { formatDateTimeLome } from '@agriconnect/shared';
import type { Metadata } from 'next';
import { getTranslations } from 'next-intl/server';
import { EmptyState, ErrorState } from '@/components/states';
import { Card } from '@/components/ui/card';
import { getSessions } from '@/lib/account';
import { ProblemText } from '@/components/problem-text';
import { RevokeSessionButton } from './revoke-session-button';

export async function generateMetadata(): Promise<Metadata> {
  const t = await getTranslations('Sessions');
  return { title: t('title') };
}

export default async function SessionsPage() {
  const [t, sessions] = await Promise.all([getTranslations('Sessions'), getSessions()]);
  return (
    <>
      <header>
        <h1 className="text-2xl font-bold tracking-tight sm:text-3xl">{t('title')}</h1>
        <p className="text-muted-foreground">{t('intro')}</p>
      </header>
      {!sessions.ok ? (
        <ErrorState title={t('loadError')}>
          <ProblemText problem={sessions.problem} />
        </ErrorState>
      ) : sessions.data.length === 0 ? (
        <EmptyState title={t('empty')} />
      ) : (
        <ul className="flex flex-col gap-3">
          {sessions.data.map((session) => (
            <li key={session.id}>
              <Card className="flex flex-col gap-1 sm:flex-row sm:items-center sm:justify-between">
                <div className="flex min-w-0 flex-col gap-0.5">
                  <p className="font-semibold break-words">
                    {session.deviceName || session.userAgent || t('unknownDevice')}
                  </p>
                  {session.current ? (
                    <p className="text-sm font-medium text-primary">{t('current')}</p>
                  ) : null}
                  {session.lastUsedAt ? (
                    <p className="text-sm text-muted-foreground">
                      {t('lastUsed', { date: formatDateTimeLome(session.lastUsedAt) })}
                    </p>
                  ) : null}
                  {session.createdAt ? (
                    <p className="text-sm text-muted-foreground">
                      {t('createdAt', { date: formatDateTimeLome(session.createdAt) })}
                    </p>
                  ) : null}
                </div>
                {!session.current && session.id ? (
                  <RevokeSessionButton sessionId={session.id} label={t('revoke')} />
                ) : null}
              </Card>
            </li>
          ))}
        </ul>
      )}
    </>
  );
}
