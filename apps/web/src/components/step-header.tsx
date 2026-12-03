import { useTranslations } from 'next-intl';

export function StepHeader({
  heading,
  intro,
  step,
}: {
  heading: string;
  intro?: string;
  step?: { current: number; total: number };
}) {
  const t = useTranslations('Common');
  return (
    <header className="flex flex-col gap-1">
      {step ? (
        <p className="text-sm font-medium text-secondary-foreground">{t('stepOf', step)}</p>
      ) : null}
      <h1 className="text-2xl font-bold tracking-tight sm:text-3xl">{heading}</h1>
      {intro ? <p className="text-muted-foreground">{intro}</p> : null}
    </header>
  );
}
