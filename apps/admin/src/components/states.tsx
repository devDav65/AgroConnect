import { getTranslations } from 'next-intl/server';
import type { ReactNode } from 'react';

export function PageHeader({
  title,
  intro,
  actions,
}: {
  title: string;
  intro?: string;
  actions?: ReactNode;
}) {
  return (
    <header className="mb-6 flex flex-wrap items-end justify-between gap-4">
      <div>
        <h1 className="text-2xl font-semibold tracking-tight">{title}</h1>
        {intro ? <p className="mt-1 text-sm text-muted-foreground">{intro}</p> : null}
      </div>
      {actions}
    </header>
  );
}

export function EmptyState({ children }: { children: ReactNode }) {
  return (
    <p
      role="status"
      className="rounded-lg border border-dashed p-8 text-center text-sm text-muted-foreground"
    >
      {children}
    </p>
  );
}

export async function Forbidden() {
  const t = await getTranslations('Common');
  return (
    <div role="alert" className="max-w-lg rounded-lg border p-6">
      <h1 className="text-xl font-semibold">{t('forbiddenTitle')}</h1>
      <p className="mt-2 text-sm text-muted-foreground">{t('forbiddenBody')}</p>
    </div>
  );
}

export async function ServerUnavailable() {
  const t = await getTranslations('Common');
  return (
    <div role="alert" className="max-w-lg rounded-lg border border-red-300 p-6">
      <h1 className="text-xl font-semibold">{t('errorTitle')}</h1>
      <p className="mt-2 text-sm text-muted-foreground">{t('offline')}</p>
    </div>
  );
}
