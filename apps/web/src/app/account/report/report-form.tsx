'use client';

import {
  REPORT_COMMENT_MAX_LENGTH,
  REPORT_REASONS,
  reportSchema,
  type Problem,
  type ReportReason,
  type ReportTargetType,
} from '@agriconnect/shared';
import { useRouter } from 'next/navigation';
import { useTranslations } from 'next-intl';
import { useState } from 'react';
import { CheckboxCard } from '@/components/checkbox-card';
import { useIsOffline } from '@/components/network-banner';
import { ProblemAlert, useFieldError } from '@/components/problem-alert';
import { Alert } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import { FormField } from '@/components/ui/input';
import { callBff } from '@/lib/client-api';

/** Motif obligatoire, commentaire facultatif ; envoyé en ligne seulement. */
export function ReportForm({
  targetType,
  targetId,
}: {
  targetType: ReportTargetType;
  targetId: string;
}) {
  const t = useTranslations('Report');
  const tc = useTranslations('Common');
  const fieldError = useFieldError();
  const router = useRouter();
  const offline = useIsOffline();
  const [reason, setReason] = useState<ReportReason | undefined>();
  const [comment, setComment] = useState('');
  const [errors, setErrors] = useState<{ reason?: string; comment?: string }>({});
  const [pending, setPending] = useState(false);
  const [problem, setProblem] = useState<Problem | null>(null);
  const [sent, setSent] = useState(false);

  if (sent) {
    return (
      <div className="flex flex-col gap-4">
        <Alert tone="success" title={t('sentTitle')}>
          {t('sentMessage')}
        </Alert>
        <Button
          type="button"
          variant="outline"
          className="self-start"
          onClick={() => router.back()}
        >
          {tc('back')}
        </Button>
      </div>
    );
  }

  async function submit(event: React.FormEvent) {
    event.preventDefault();
    const parsed = reportSchema.safeParse({ reason, comment });
    if (!parsed.success) {
      const next: { reason?: string; comment?: string } = {};
      for (const issue of parsed.error.issues) {
        const field = issue.path[0] === 'reason' ? 'reason' : 'comment';
        next[field] ??= fieldError(issue.message);
      }
      setErrors(next);
      return;
    }
    setErrors({});
    setProblem(null);
    setPending(true);
    const result = await callBff('/api/me/reports', 'POST', {
      targetType,
      targetId,
      ...parsed.data,
    });
    setPending(false);
    if (!result.ok) setProblem(result.problem);
    else setSent(true);
  }

  return (
    <form className="flex flex-col gap-4" noValidate onSubmit={(event) => void submit(event)}>
      {offline ? <Alert tone="offline">{t('offline')}</Alert> : null}
      <fieldset
        className="flex flex-col gap-3"
        aria-describedby={errors.reason ? 'reason-error' : undefined}
      >
        <legend className="mb-2 font-semibold">{t('reason')}</legend>
        {REPORT_REASONS.map((code) => (
          <CheckboxCard
            key={code}
            type="radio"
            name="reason"
            checked={reason === code}
            onChange={() => setReason(code)}
            label={t(`reasons.${code}`)}
            description={t(`reasonHints.${code}`)}
          />
        ))}
        {errors.reason ? (
          <p id="reason-error" role="alert" className="text-sm font-medium text-destructive">
            {errors.reason}
          </p>
        ) : null}
      </fieldset>
      <FormField id="comment" label={t('comment')} hint={t('commentHint')} error={errors.comment}>
        {(aria) => (
          <textarea
            {...aria}
            value={comment}
            onChange={(event) => setComment(event.target.value)}
            rows={3}
            maxLength={REPORT_COMMENT_MAX_LENGTH}
            className="w-full rounded-lg border-[1.5px] border-input bg-card p-3 text-base outline-none focus-visible:border-ring focus-visible:ring-3 focus-visible:ring-ring/30 aria-invalid:border-destructive"
          />
        )}
      </FormField>
      <ProblemAlert problem={problem} />
      <Button
        type="submit"
        className="self-start"
        disabled={offline || pending}
        aria-busy={pending}
      >
        {t('send')}
      </Button>
    </form>
  );
}
