import { formatTgPhone, OTP_LENGTH, otpSchema, type Problem } from '@agriconnect/shared';
import { useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';
import type { Result } from '@/api/client';
import { requestOtp } from '@/auth/auth-api';
import { useFlowStore } from '@/flows/flow-store';
import { useFieldError, useProblemMessage } from '@/lib/problem-message';
import { spacing } from '@/theme/tokens';
import { useIsOffline } from './network-banner';
import { StepHeader } from './step-header';
import { Banner, Button, OtpInput, Screen } from './ui';

export const RESEND_DELAY_SECONDS = 60;

/** Secondes restantes avant de pouvoir redemander un code. */
function useCountdown(until: number | null) {
  const [now, setNow] = useState(() => Date.now());
  useEffect(() => {
    if (until === null || until <= Date.now()) return;
    const timer = setInterval(() => setNow(Date.now()), 1000);
    return () => clearInterval(timer);
  }, [until]);
  return until === null ? 0 : Math.max(0, Math.ceil((until - now) / 1000));
}

/** Codes qui rendent le code actuel inutilisable : on met en avant le renvoi. */
const DEAD_CODE = ['OTP_EXPIRED', 'OTP_TOO_MANY_ATTEMPTS'];

/**
 * Dernière étape des parcours inscription et mot de passe oublié : saisie du code, renvoi avec
 * compte à rebours. `onSubmit` envoie tout (le code n'est vérifié qu'à ce moment par le backend).
 */
export function OtpStep({
  purpose,
  step,
  onSubmit,
  renderProblemAction,
}: {
  purpose: 'SIGNUP' | 'PASSWORD_RESET';
  step: { current: number; total: number };
  onSubmit: (otp: string) => Promise<Result<unknown>>;
  /** Action complémentaire selon l'erreur (ex. « Se connecter » si le numéro a déjà un compte). */
  renderProblemAction?: (problem: Problem) => React.ReactNode;
}) {
  const { t } = useTranslation();
  const message = useProblemMessage();
  const fieldError = useFieldError();
  const offline = useIsOffline();
  const { phone, otpSentAt, set } = useFlowStore();
  const [otp, setOtp] = useState('');
  const [problem, setProblem] = useState<Problem | null>(null);
  const [formError, setFormError] = useState<string>();
  const [submitting, setSubmitting] = useState(false);
  const [resending, setResending] = useState(false);
  const [resent, setResent] = useState(false);
  const [resendUntil, setResendUntil] = useState<number | null>(
    otpSentAt ? otpSentAt + RESEND_DELAY_SECONDS * 1000 : null,
  );
  const remaining = useCountdown(resendUntil);

  async function submit(code = otp) {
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
      if (result.problem.code === 'OTP_INVALID' || DEAD_CODE.includes(result.problem.code)) {
        setOtp('');
      }
    }
  }

  async function resend() {
    setProblem(null);
    setResent(false);
    setResending(true);
    const result = await requestOtp(phone, purpose);
    setResending(false);
    if (result.ok) {
      const sentAt = Date.now();
      set({ otpSentAt: sentAt });
      setResendUntil(sentAt + RESEND_DELAY_SECONDS * 1000);
      setResent(true);
      setOtp('');
    } else {
      if (result.problem.code === 'OTP_RESEND_TOO_EARLY' && result.problem.retryAfterSeconds) {
        setResendUntil(Date.now() + result.problem.retryAfterSeconds * 1000);
      }
      setProblem(result.problem);
    }
  }

  const deadCode = problem !== null && DEAD_CODE.includes(problem.code);

  return (
    <Screen>
      <StepHeader
        heading={t('otp.heading')}
        intro={t('otp.sentTo', { phone: formatTgPhone(phone) })}
        step={step}
      />
      <OtpInput
        label={t('otp.label')}
        value={otp}
        onChange={(value) => {
          setOtp(value);
          setFormError(undefined);
          // Code complet (saisi, collé ou rempli depuis le SMS) : envoi direct.
          if (value.length === OTP_LENGTH && !submitting && !offline) void submit(value);
        }}
        error={fieldError(formError)}
        length={OTP_LENGTH}
      />
      {resent ? <Banner tone="success" message={t('otp.resent')} /> : null}
      {problem ? (
        <View style={{ gap: spacing.sm }}>
          <Banner tone="danger" message={message(problem)} testID="problem-banner" />
          {renderProblemAction?.(problem)}
        </View>
      ) : null}
      {!deadCode ? (
        <Button
          label={purposeLabel(t, purpose)}
          onPress={() => void submit()}
          loading={submitting}
          disabled={offline}
          accessibilityHint={offline ? t('common.offlineDisabled') : undefined}
        />
      ) : null}
      <Button
        variant={deadCode ? 'primary' : 'secondary'}
        label={remaining > 0 ? t('otp.resendIn', { seconds: remaining }) : t('otp.resend')}
        onPress={() => void resend()}
        loading={resending}
        disabled={remaining > 0 || offline}
      />
    </Screen>
  );
}

function purposeLabel(t: (key: string) => string, purpose: 'SIGNUP' | 'PASSWORD_RESET') {
  return purpose === 'SIGNUP' ? t('register.create') : t('forgot.submit');
}
