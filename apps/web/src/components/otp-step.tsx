'use client';

import { formatTgPhone, OTP_LENGTH, otpSchema, type Problem } from '@agriconnect/shared';
import { useTranslations } from 'next-intl';
import { useEffect, useState, type ReactNode } from 'react';
import { Alert } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import { FormField } from '@/components/ui/input';
import { callBff, type ClientResult } from '@/lib/client-api';
import { useIsOffline } from './network-banner';
import { OtpField } from './otp-field';
import { ProblemAlert, useFieldError } from './problem-alert';
import { StepHeader } from './step-header';

export const RESEND_DELAY_SECONDS = 60;
const DEAD_CODE = ['OTP_EXPIRED', 'OTP_TOO_MANY_ATTEMPTS'];

function useCountdown(until: number | null) {
  const [now, setNow] = useState(() => Date.now());
  useEffect(() => {
    if (until === null) return;
    const timer = setInterval(() => setNow(Date.now()), 1000);
    return () => clearInterval(timer);
  }, [until]);
  return until === null ? 0 : Math.max(0, Math.ceil((until - now) / 1000));
}

/**
 * Dernière étape de l'inscription et du mot de passe oublié : saisie du code et renvoi avec
 * compte à rebours. `onSubmit` envoie tout (le code n'est vérifié qu'à ce moment).
 */
export function OtpStep({
  phone,
  purpose,
  step,
  submitLabel,
  onSubmit,
  problemAction,
}: {
  phone: string;
  purpose: 'SIGNUP' | 'PASSWORD_RESET';
  step: { current: number; total: number };
  submitLabel: string;
  onSubmit: (otp: string) => Promise<ClientResult<unknown>>;
  problemAction?: (problem: Problem) => ReactNode;
}) {
  const t = useTranslations('Otp');
  const tCommon = useTranslations('Common');
  const fieldError = useFieldError();
  const offline = useIsOffline();
  const [otp, setOtp] = useState('');
  const [formError, setFormError] = useState<string>();
  const [problem, setProblem] = useState<Problem | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [resending, setResending] = useState(false);
  const [resent, setResent] = useState(false);
  // L'étape s'affiche juste après l'envoi du code : le délai de renvoi part de là.
  const [resendUntil, setResendUntil] = useState<number | null>(
    () => Date.now() + RESEND_DELAY_SECONDS * 1000,
  );
  const remaining = useCountdown(resendUntil);
  const deadCode = problem !== null && DEAD_CODE.includes(problem.code);

  async function submit(code: string) {
    const parsed = otpSchema.safeParse({ otp: code });
    if (!parsed.success) {
      setFormError(parsed.error.issues[0]?.message);
      return;
    }
    setFormError(undefined);
    setProblem(null);
    setSubmitting(true);
    const result = await onSubmit(parsed.data.otp);
    setSubmitting(false);
    if (!result.ok) {
      setProblem(result.problem);
      setResent(false);
      setOtp('');
    }
  }

  async function resend() {
    setProblem(null);
    setResent(false);
    setResending(true);
    const result = await callBff('/api/auth/otp', 'POST', { phone, purpose });
    setResending(false);
    if (result.ok) {
      setResendUntil(Date.now() + RESEND_DELAY_SECONDS * 1000);
      setResent(true);
      setOtp('');
      return;
    }
    if (result.problem.code === 'OTP_RESEND_TOO_EARLY' && result.problem.retryAfterSeconds) {
      setResendUntil(Date.now() + result.problem.retryAfterSeconds * 1000);
    }
    setProblem(result.problem);
  }

  return (
    <form
      className="flex flex-col gap-5"
      noValidate
      onSubmit={(event) => {
        event.preventDefault();
        void submit(otp);
      }}
    >
      <StepHeader
        heading={t('heading')}
        intro={t('sentTo', { phone: formatTgPhone(phone) })}
        step={step}
      />
      <FormField id="otp" label={t('label')} error={fieldError(formError)}>
        {(aria) => (
          <OtpField
            {...aria}
            value={otp}
            onChange={(value) => {
              setOtp(value);
              setFormError(undefined);
              if (value.length === OTP_LENGTH && !submitting && !offline) void submit(value);
            }}
          />
        )}
      </FormField>
      {resent ? <Alert tone="success">{t('resent')}</Alert> : null}
      <ProblemAlert problem={problem}>{problem ? problemAction?.(problem) : null}</ProblemAlert>
      <div className="flex flex-col gap-3 sm:flex-row">
        {!deadCode ? (
          <Button type="submit" disabled={submitting || offline} aria-busy={submitting}>
            {submitLabel}
          </Button>
        ) : null}
        <Button
          type="button"
          variant={deadCode ? 'default' : 'outline'}
          disabled={remaining > 0 || resending || offline}
          onClick={() => void resend()}
        >
          {remaining > 0 ? t('resendIn', { seconds: remaining }) : t('resend')}
        </Button>
      </div>
      {offline ? (
        <p className="text-sm text-muted-foreground">{tCommon('offlineDisabled')}</p>
      ) : null}
    </form>
  );
}
