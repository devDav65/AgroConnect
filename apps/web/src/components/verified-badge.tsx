import { BadgeCheck } from 'lucide-react';
import { useTranslations } from 'next-intl';

/** Badge « Vérifié » : icône toujours accompagnée de son libellé (identité contrôlée par l'équipe). */
export function VerifiedBadge() {
  const t = useTranslations('Trust');
  return (
    <span
      className="inline-flex w-fit items-center gap-1 rounded-full bg-success-soft px-2 py-0.5 text-sm font-medium text-primary"
      title={t('verifiedTitle')}
    >
      <BadgeCheck aria-hidden className="size-4" />
      {t('verified')}
    </span>
  );
}
