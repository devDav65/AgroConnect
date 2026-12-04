import { canRequestVerification, formatDateLome } from '@agriconnect/shared';
import type { Metadata } from 'next';
import { getTranslations } from 'next-intl/server';
import { ProblemText } from '@/components/problem-text';
import { ErrorState } from '@/components/states';
import { Card } from '@/components/ui/card';
import { VerifiedBadge } from '@/components/verified-badge';
import { getMyVerification } from '@/lib/moderation';
import { VerificationForm } from './verification-form';

export async function generateMetadata(): Promise<Metadata> {
  const t = await getTranslations('Verification');
  return { title: t('title') };
}

/** Vérification d'identité : statut du compte, puis demande (consentement, recto, verso). */
export default async function VerificationPage() {
  const [t, result] = await Promise.all([getTranslations('Verification'), getMyVerification()]);
  if (!result.ok) {
    return (
      <ErrorState title={t('loadError')}>
        <ProblemText problem={result.problem} />
      </ErrorState>
    );
  }
  const data = result.data;
  const status = data.accountStatus ?? 'UNVERIFIED';
  return (
    <>
      <h1 className="text-2xl font-bold tracking-tight sm:text-3xl">{t('title')}</h1>
      <Card className="flex flex-col gap-2">
        <p className="text-sm text-muted-foreground">{t('statusLabel')}</p>
        <p className="text-xl font-semibold">{t(`statuses.${status}`)}</p>
        {status === 'VERIFIED' ? <VerifiedBadge /> : null}
        <p className="text-muted-foreground">{t(`statusHints.${status}`)}</p>
        {status === 'PENDING' && data.submittedAt ? (
          <p className="text-sm text-muted-foreground">
            {t('submittedAt', { date: formatDateLome(data.submittedAt) })}
          </p>
        ) : null}
        {status === 'REJECTED' && data.rejectionReason ? (
          <p className="font-semibold">{t('rejectionReason', { reason: data.rejectionReason })}</p>
        ) : null}
      </Card>
      {canRequestVerification(status) ? (
        <VerificationForm consentVersion={data.consentVersion ?? ''} />
      ) : null}
    </>
  );
}
