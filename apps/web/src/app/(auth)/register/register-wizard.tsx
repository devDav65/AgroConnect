'use client';

import { zodResolver } from '@hookform/resolvers/zod';
import {
  registerInfoSchema,
  rolesSchema,
  SELF_ASSIGNABLE_ROLES,
  type Problem,
  type SelfAssignableRole,
} from '@agriconnect/shared';
import { ShoppingCart, Sprout, Store, Truck } from 'lucide-react';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { useTranslations } from 'next-intl';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { CheckboxCard } from '@/components/checkbox-card';
import { useIsOffline } from '@/components/network-banner';
import { OtpStep } from '@/components/otp-step';
import { ProblemAlert, useFieldError } from '@/components/problem-alert';
import { StepHeader } from '@/components/step-header';
import { Alert } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import { FormField, Input } from '@/components/ui/input';
import { callBff } from '@/lib/client-api';

const ICONS: Record<SelfAssignableRole, React.ReactNode> = {
  PRODUCER: <Sprout className="size-8" />,
  BUYER: <ShoppingCart className="size-8" />,
  SUPPLIER: <Store className="size-8" />,
  TRANSPORTER: <Truck className="size-8" />,
};

type Info = {
  displayName: string;
  phone: string;
  password: string;
  confirmation: string;
  acceptTerms: boolean;
};

/**
 * Inscription en 3 étapes : activités → informations (envoi du code) → code SMS (création du
 * compte). Les données restent en mémoire dans la page, jamais dans le stockage du navigateur.
 */
export function RegisterWizard() {
  const [step, setStep] = useState<'roles' | 'info' | 'otp'>('roles');
  const [roles, setRoles] = useState<SelfAssignableRole[]>([]);
  const [info, setInfo] = useState<Info | null>(null);
  const router = useRouter();
  const t = useTranslations('Register');

  if (step === 'roles') {
    return (
      <RolesStep
        initial={roles}
        onNext={(selected) => {
          setRoles(selected);
          setStep('info');
        }}
      />
    );
  }
  if (step === 'info' || !info) {
    return (
      <InfoStep
        initial={info}
        onBack={() => setStep('roles')}
        onSent={(values) => {
          setInfo(values);
          setStep('otp');
        }}
      />
    );
  }
  return (
    <OtpStep
      phone={info.phone}
      purpose="SIGNUP"
      step={{ current: 3, total: 3 }}
      submitLabel={t('create')}
      onSubmit={async (otp) => {
        const result = await callBff('/api/auth/register', 'POST', {
          displayName: info.displayName,
          phone: info.phone,
          password: info.password,
          otp,
          roles,
          acceptTerms: true,
        });
        if (result.ok) {
          router.replace('/account');
          router.refresh();
        }
        return result;
      }}
      problemAction={(problem) =>
        problem.code === 'PHONE_ALREADY_REGISTERED' ? (
          <Link href="/login" className="mt-2 inline-block font-semibold underline">
            {t('goToLogin')}
          </Link>
        ) : problem.code === 'PASSWORD_TOO_WEAK' || problem.code === 'VALIDATION_FAILED' ? (
          <Button type="button" variant="outline" className="mt-2" onClick={() => setStep('info')}>
            {t('editInfo')}
          </Button>
        ) : null
      }
    />
  );
}

function RolesStep({
  initial,
  onNext,
}: {
  initial: SelfAssignableRole[];
  onNext: (roles: SelfAssignableRole[]) => void;
}) {
  const t = useTranslations('Roles');
  const tCommon = useTranslations('Common');
  const tForms = useTranslations('Forms');
  const [roles, setRoles] = useState(initial);
  const [error, setError] = useState(false);
  return (
    <form
      className="flex flex-col gap-5"
      noValidate
      onSubmit={(event) => {
        event.preventDefault();
        if (!rolesSchema.safeParse({ roles }).success) setError(true);
        else onNext(roles);
      }}
    >
      <StepHeader heading={t('heading')} intro={t('intro')} step={{ current: 1, total: 3 }} />
      <fieldset className="flex flex-col gap-3">
        <legend className="sr-only">{t('heading')}</legend>
        {SELF_ASSIGNABLE_ROLES.map((role) => (
          <CheckboxCard
            key={role}
            icon={ICONS[role]}
            label={t(role)}
            description={t(`${role}_hint`)}
            checked={roles.includes(role)}
            onChange={(checked) => {
              setError(false);
              setRoles((current) =>
                checked ? [...current, role] : current.filter((r) => r !== role),
              );
            }}
          />
        ))}
      </fieldset>
      {error ? <Alert tone="danger">{tForms('rolesRequired')}</Alert> : null}
      <Button type="submit">{tCommon('continue')}</Button>
    </form>
  );
}

function InfoStep({
  initial,
  onBack,
  onSent,
}: {
  initial: Info | null;
  onBack: () => void;
  onSent: (info: Info) => void;
}) {
  const t = useTranslations('Register');
  const tCommon = useTranslations('Common');
  const fieldError = useFieldError();
  const offline = useIsOffline();
  const [problem, setProblem] = useState<Problem | null>(null);
  const { register, handleSubmit, formState } = useForm<Info, unknown, Info>({
    resolver: zodResolver(registerInfoSchema),
    defaultValues: initial ?? {
      displayName: '',
      phone: '',
      password: '',
      confirmation: '',
      acceptTerms: false,
    },
  });
  const errors = formState.errors;

  const onSubmit = handleSubmit(async (values) => {
    setProblem(null);
    const result = await callBff('/api/auth/otp', 'POST', {
      phone: values.phone,
      purpose: 'SIGNUP',
    });
    // Code déjà envoyé il y a moins d'une minute : on passe quand même à la saisie.
    if (!result.ok && result.problem.code !== 'OTP_RESEND_TOO_EARLY') {
      setProblem(result.problem);
      return;
    }
    onSent(values);
  });

  return (
    <form className="flex flex-col gap-5" noValidate onSubmit={(event) => void onSubmit(event)}>
      <StepHeader heading={t('infoHeading')} step={{ current: 2, total: 3 }} />
      <FormField
        id="displayName"
        label={t('displayName')}
        hint={t('displayNameHint')}
        error={fieldError(errors.displayName?.message)}
      >
        {(aria) => <Input {...aria} {...register('displayName')} autoComplete="name" />}
      </FormField>
      <FormField
        id="phone"
        label={t('phone')}
        hint={t('phoneHint')}
        error={fieldError(errors.phone?.message)}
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
      <FormField
        id="password"
        label={t('password')}
        hint={t('passwordHint')}
        error={fieldError(errors.password?.message)}
      >
        {(aria) => (
          <Input {...aria} {...register('password')} type="password" autoComplete="new-password" />
        )}
      </FormField>
      <FormField
        id="confirmation"
        label={t('confirmation')}
        error={fieldError(errors.confirmation?.message)}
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
      <div className="flex flex-col gap-1.5">
        <label className="flex min-h-12 cursor-pointer items-center gap-3">
          <input
            type="checkbox"
            {...register('acceptTerms')}
            aria-invalid={Boolean(errors.acceptTerms)}
            aria-describedby={errors.acceptTerms ? 'acceptTerms-error' : undefined}
            className="size-6 accent-primary"
          />
          <span>{t('acceptTerms')}</span>
        </label>
        {errors.acceptTerms ? (
          <p id="acceptTerms-error" className="text-sm text-destructive">
            {fieldError(errors.acceptTerms.message)}
          </p>
        ) : null}
      </div>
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
          {t('sendCode')}
        </Button>
      </div>
      {offline ? (
        <p className="text-sm text-muted-foreground">{tCommon('offlineDisabled')}</p>
      ) : null}
    </form>
  );
}
