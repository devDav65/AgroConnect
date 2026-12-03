import { zodResolver } from '@hookform/resolvers/zod';
import { loginSchema, type Problem } from '@agriconnect/shared';
import { router, useLocalSearchParams } from 'expo-router';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { login } from '@/auth/auth-api';
import { useAuthStore } from '@/auth/auth-store';
import { FormTextField } from '@/components/form-text-field';
import { useIsOffline } from '@/components/network-banner';
import { ProblemBanner } from '@/components/problem-banner';
import { StepHeader } from '@/components/step-header';
import { Banner, Button, Screen } from '@/components/ui';
import { useFlowStore } from '@/flows/flow-store';

type LoginInput = { phone: string; password: string };

export default function LoginScreen() {
  const { t } = useTranslation();
  const offline = useIsOffline();
  const { reset } = useLocalSearchParams<{ reset?: string }>();
  const signOutReason = useAuthStore((s) => s.signOutReason);
  const [problem, setProblem] = useState<Problem | null>(null);
  const { control, handleSubmit, formState } = useForm<LoginInput, unknown, LoginInput>({
    resolver: zodResolver(loginSchema),
    defaultValues: { phone: useFlowStore.getState().phone, password: '' },
  });

  const onSubmit = handleSubmit(async ({ phone, password }) => {
    setProblem(null);
    const result = await login(phone, password);
    // Succès : la garde de navigation ouvre l'espace connecté.
    if (!result.ok) setProblem(result.problem);
  });

  return (
    <Screen>
      <StepHeader heading={t('login.heading')} />
      {reset ? <Banner tone="success" message={t('login.passwordReset')} /> : null}
      {signOutReason === 'sessionExpired' ? (
        <Banner tone="warning" message={t('login.sessionExpired')} testID="session-expired" />
      ) : null}
      <FormTextField
        control={control}
        name="phone"
        label={t('login.phone')}
        keyboardType="phone-pad"
        autoComplete="tel"
        textContentType="telephoneNumber"
        placeholder="90 12 34 56"
      />
      <FormTextField
        control={control}
        name="password"
        label={t('login.password')}
        secureTextEntry
        autoComplete="current-password"
        textContentType="password"
        onSubmitEditing={() => void onSubmit()}
      />
      <ProblemBanner problem={problem} />
      <Button
        label={t('login.submit')}
        onPress={() => void onSubmit()}
        loading={formState.isSubmitting}
        disabled={offline}
        accessibilityHint={offline ? t('common.offlineDisabled') : undefined}
      />
      <Button
        variant="text"
        label={t('login.forgot')}
        onPress={() => router.push('/forgot-password/phone')}
      />
      <Button
        variant="text"
        label={t('login.noAccount')}
        onPress={() => {
          useFlowStore.getState().reset();
          router.push('/register/roles');
        }}
      />
    </Screen>
  );
}
