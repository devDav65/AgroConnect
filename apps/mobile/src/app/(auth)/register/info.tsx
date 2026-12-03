import { zodResolver } from '@hookform/resolvers/zod';
import { registerInfoSchema, type Problem } from '@agriconnect/shared';
import { router } from 'expo-router';
import { useState } from 'react';
import { Controller, useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { requestOtp } from '@/auth/auth-api';
import { CheckboxCard } from '@/components/checkbox-card';
import { FormTextField } from '@/components/form-text-field';
import { useIsOffline } from '@/components/network-banner';
import { ProblemBanner } from '@/components/problem-banner';
import { StepHeader } from '@/components/step-header';
import { Button, Screen, Text } from '@/components/ui';
import { useFlowStore } from '@/flows/flow-store';
import { useFieldError } from '@/lib/problem-message';
import { colors } from '@/theme/tokens';

type InfoInput = {
  displayName: string;
  phone: string;
  password: string;
  confirmation: string;
  acceptTerms: boolean;
};

export default function RegisterInfoScreen() {
  const { t } = useTranslation();
  const offline = useIsOffline();
  const fieldError = useFieldError();
  const flow = useFlowStore.getState();
  const [problem, setProblem] = useState<Problem | null>(null);
  const { control, handleSubmit, formState } = useForm<InfoInput, unknown, InfoInput>({
    resolver: zodResolver(registerInfoSchema),
    defaultValues: {
      displayName: flow.displayName,
      phone: flow.phone,
      password: flow.password,
      confirmation: flow.password,
      acceptTerms: false,
    },
  });

  const onSubmit = handleSubmit(async ({ displayName, phone, password }) => {
    setProblem(null);
    const result = await requestOtp(phone, 'SIGNUP');
    // Code déjà envoyé il y a moins d'une minute : on peut quand même passer à la saisie.
    if (!result.ok && result.problem.code !== 'OTP_RESEND_TOO_EARLY') {
      setProblem(result.problem);
      return;
    }
    const store = useFlowStore.getState();
    const samePhone = store.phone === phone;
    store.set({ displayName, phone, password });
    if (result.ok || !samePhone) store.markOtpSent();
    else store.ensureOtpSentAt();
    router.push('/register/otp');
  });

  return (
    <Screen>
      <StepHeader heading={t('register.infoHeading')} step={{ current: 2, total: 3 }} />
      <FormTextField
        control={control}
        name="displayName"
        label={t('register.displayName')}
        hint={t('register.displayNameHint')}
        autoComplete="name"
        textContentType="name"
        autoCapitalize="words"
      />
      <FormTextField
        control={control}
        name="phone"
        label={t('register.phone')}
        hint={t('register.phoneHint')}
        keyboardType="phone-pad"
        autoComplete="tel"
        textContentType="telephoneNumber"
        placeholder="90 12 34 56"
      />
      <FormTextField
        control={control}
        name="password"
        label={t('register.password')}
        hint={t('register.passwordHint')}
        secureTextEntry
        autoComplete="new-password"
        textContentType="newPassword"
      />
      <FormTextField
        control={control}
        name="confirmation"
        label={t('register.confirmation')}
        secureTextEntry
        autoComplete="new-password"
        textContentType="newPassword"
      />
      <Controller
        control={control}
        name="acceptTerms"
        render={({ field, fieldState }) => (
          <>
            <CheckboxCard
              label={t('register.acceptTerms')}
              checked={field.value}
              onToggle={() => field.onChange(!field.value)}
            />
            {fieldState.error ? (
              <Text variant="small" color={colors.danger} accessibilityLiveRegion="polite">
                {fieldError(fieldState.error.message)}
              </Text>
            ) : null}
          </>
        )}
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
