import type { Metadata } from 'next';
import { getTranslations } from 'next-intl/server';
import { ForgotPasswordWizard } from './forgot-password-wizard';

export async function generateMetadata(): Promise<Metadata> {
  const t = await getTranslations('Forgot');
  return { title: t('title') };
}

export default function ForgotPasswordPage() {
  return <ForgotPasswordWizard />;
}
