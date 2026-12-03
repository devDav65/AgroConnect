'use client';

import { zodResolver } from '@hookform/resolvers/zod';
import { newPasswordSchema, phoneSchema, type Problem } from '@agriconnect/shared';
import { useRouter } from 'next/navigation';
import { useTranslations } from 'next-intl';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { useIsOffline } from '@/components/network-banner';
import { OtpStep } from '@/components/otp-step';
import { ProblemAlert, useFieldError } from '@/components/problem-alert';
import { StepHeader } from '@/components/step-header';
import { Button } from '@/components/ui/button';
import { FormField, Input } from '@/components/ui/input';
import { callBff } from '@/lib/client-api';

/** Mot de passe oublié : numéro → nouveau mot de passe (envoi du code) → code SMS. */
export function ForgotPasswordWizard() {
  const [step, setStep] = useState<'phone' | 'password' | 'otp'>('phone');
  const [phone, setPhone] = useState('');
  const [password, setPassword] = useState('');
  const router = useRouter();
  const t = useTranslations('Forgot');

  if (step === 'phone') {
    return (
      <PhoneStep
        initial={phone}
        onNext={(value) => {
          setPhone(value);
          setStep('password');
        }}
      />
    );
  }
  if (step === 'password') {
    return (
      <PasswordStep
        phone={phone}
        onBack={() => setStep('phone')}
        onSent={(value) => {
          setPassword(value);
          setStep('otp');
        }}
      />
    );
  }
  return (
    <OtpStep
      phone={phone}
      purpose="PASSWORD_RESET"
      step={{ current: 3, total: 3 }}
      submitLabel={t('submit')}
      onSubmit={async (otp) => {
        const result = await callBff('/api/auth/password-reset', 'POST', {
          phone,
          newPassword: password,
          otp,
        });
        if (result.ok) {
          setPassword('');
          router.replace('/login?reset=1');
        }
        return result;
      }}
      problemAction={(problem) =>
        problem.code === 'PASSWORD_TOO_WEAK' ? (
          <Button
            type="button"
            variant="outline"
            className="mt-2"
            onClick={() => setStep('password')}
          >
            {t('editPassword')}
          </Button>
        ) : null
      }
    />
  );
}

function PhoneStep({ initial, onNext }: { initial: string; onNext: (phone: string) => void }) {
  const t = useTranslations('Forgot');
  const tLogin = useTranslations('Login');
  const tCommon = useTranslations('Common');
  const fieldError = useFieldError();
  const { register, handleSubmit, formState } = useForm<
    { phone: string },
    unknown,
    { phone: string }
  >({
    resolver: zodResolver(phoneSchema),
    defaultValues: { phone: initial },
  });
  return (
    <form
      className="flex flex-col gap-5"
      noValidate
      onSubmit={(event) => void handleSubmit(({ phone }) => onNext(phone))(event)}
    >
      <StepHeader
        heading={t('phoneHeading')}
        intro={t('phoneIntro')}
        step={{ current: 1, total: 3 }}
      />
      <FormField
        id="phone"
        label={tLogin('phone')}
        error={fieldError(formState.errors.phone?.message)}
      >
        {(aria) => (
          <Input
            {...aria}
            {...register('phone')}
            type="tel"
            inputMode="tel"
            autoComplete="tel"
            placeholder="90 12 34 56"
          />
        )}
      </FormField>
      <Button type="submit">{tCommon('continue')}</Button>
    </form>
  );
}

type PasswordInput = { password: string; confirmation: string };

function PasswordStep({
  phone,
  onBack,
  onSent,
}: {
  phone: string;
  onBack: () => void;
  onSent: (password: string) => void;
}) {
  const t = useTranslations('Forgot');
  const tRegister = useTranslations('Register');
  const tCommon = useTranslations('Common');
  const fieldError = useFieldError();
  const offline = useIsOffline();
  const [problem, setProblem] = useState<Problem | null>(null);
  const { register, handleSubmit, formState } = useForm<PasswordInput, unknown, PasswordInput>({
    resolver: zodResolver(newPasswordSchema),
    defaultValues: { password: '', confirmation: '' },
  });
  const onSubmit = handleSubmit(async ({ password }) => {
    setProblem(null);
    const result = await callBff('/api/auth/otp', 'POST', { phone, purpose: 'PASSWORD_RESET' });
    if (!result.ok && result.problem.code !== 'OTP_RESEND_TOO_EARLY') {
      setProblem(result.problem);
      return;
    }
    onSent(password);
  });
  return (
    <form className="flex flex-col gap-5" noValidate onSubmit={(event) => void onSubmit(event)}>
      <StepHeader heading={t('passwordHeading')} step={{ current: 2, total: 3 }} />
      <FormField
        id="password"
        label={t('password')}
        hint={tRegister('passwordHint')}
        error={fieldError(formState.errors.password?.message)}
      >
        {(aria) => (
          <Input {...aria} {...register('password')} type="password" autoComplete="new-password" />
        )}
      </FormField>
      <FormField
        id="confirmation"
        label={t('confirmation')}
        error={fieldError(formState.errors.confirmation?.message)}
      >
        {(aria) => (
          <Input
            {...aria}
            {...register('confirmation')}
            type="password"
            autoComplete="new-password"
          />
        )}
      </FormField>
      <ProblemAlert problem={problem} />
      <div className="flex flex-col-reverse gap-3 sm:flex-row sm:justify-between">
        <Button type="button" variant="ghost" onClick={onBack}>
          {tCommon('back')}
        </Button>
        <Button
          type="submit"
          disabled={formState.isSubmitting || offline}
          aria-busy={formState.isSubmitting}
        >
          {tRegister('sendCode')}
        </Button>
      </div>
    </form>
  );
}
