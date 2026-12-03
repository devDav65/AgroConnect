import type { Metadata } from 'next';
import { getTranslations } from 'next-intl/server';
import { Card } from '@/components/ui/card';
import { ChangePasswordForm } from './change-password-form';

export async function generateMetadata(): Promise<Metadata> {
  const t = await getTranslations('ChangePassword');
  return { title: t('title') };
}

export default async function ChangePasswordPage() {
  const t = await getTranslations('ChangePassword');
  return (
    <>
      <h1 className="text-2xl font-bold tracking-tight sm:text-3xl">{t('title')}</h1>
      <Card className="max-w-lg">
        <ChangePasswordForm />
      </Card>
    </>
  );
}
