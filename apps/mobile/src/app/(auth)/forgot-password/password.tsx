import { zodResolver } from '@hookform/resolvers/zod';
import { newPasswordSchema, type Problem } from '@agriconnect/shared';
import { router } from 'expo-router';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { requestOtp } from '@/auth/auth-api';
import { FormTextField } from '@/components/form-text-field';
import { useIsOffline } from '@/components/network-banner';
import { ProblemBanner } from '@/components/problem-banner';
import { StepHeader } from '@/components/step-header';
import { Button, Screen } from '@/components/ui';
import { useFlowStore } from '@/flows/flow-store';

type PasswordInput = { password: string; confirmation: string };

export default function ForgotPasswordScreen() {
  const { t } = useTranslation();
  const offline = useIsOffline();
  const [problem, setProblem] = useState<Problem | null>(null);
  const { control, handleSubmit, formState } = useForm<PasswordInput, unknown, PasswordInput>({
    resolver: zodResolver(newPasswordSchema),
    defaultValues: { password: '', confirmation: '' },
  });

  const onSubmit = handleSubmit(async ({ password }) => {
    setProblem(null);
    const flow = useFlowStore.getState();
    const result = await requestOtp(flow.phone, 'PASSWORD_RESET');
    if (!result.ok && result.problem.code !== 'OTP_RESEND_TOO_EARLY') {
      setProblem(result.problem);
      return;
    }
    flow.set({ password });
    if (result.ok) flow.markOtpSent();
    else flow.ensureOtpSentAt();
    router.push('/forgot-password/otp');
  });

  return (
    <Screen>
      <StepHeader heading={t('forgot.passwordHeading')} step={{ current: 2, total: 3 }} />
      <FormTextField
        control={control}
        name="password"
        label={t('forgot.password')}
        hint={t('register.passwordHint')}
        secureTextEntry
        autoComplete="new-password"
        textContentType="newPassword"
      />
      <FormTextField
        control={control}
        name="confirmation"
        label={t('forgot.confirmation')}
        secureTextEntry
        autoComplete="new-password"
        textContentType="newPassword"
      />
      <ProblemBanner problem={problem} />
      <Button
        label={t('register.sendCode')}
        onPress={() => void onSubmit()}
        loading={formState.isSubmitting}
        disabled={offline}
        accessibilityHint={offline ? t('common.offlineDisabled') : undefined}
      />
    </Screen>
  );
}
