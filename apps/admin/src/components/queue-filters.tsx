import Link from 'next/link';
import { getTranslations } from 'next-intl/server';
import { Label, Select } from '@/components/ui/input';

export type QueueFilter = {
  name: string;
  label: string;
  value: string | undefined;
  /** Valeur de l'option « Tous » (par défaut vide). */
  allValue?: string;
  options: { value: string; label: string }[];
};

/** Filtres d'une file de modération (formulaire GET : fonctionne sans JavaScript). */
export async function QueueFilters({
  basePath,
  filters,
}: {
  basePath: string;
  filters: QueueFilter[];
}) {
  const t = await getTranslations('Common');
  return (
    <form
      method="get"
      action={basePath}
      role="search"
      className="mb-4 flex flex-wrap items-end gap-3 rounded-xl border p-4"
    >
      {filters.map((filter) => (
        <div key={filter.name} className="flex min-w-48 flex-col gap-1.5">
          <Label htmlFor={filter.name}>{filter.label}</Label>
          <Select id={filter.name} name={filter.name} defaultValue={filter.value ?? ''}>
            <option value={filter.allValue ?? ''}>{t('all')}</option>
            {filter.options.map((option) => (
              <option key={option.value} value={option.value}>
                {option.label}
              </option>
            ))}
          </Select>
        </div>
      ))}
      <div className="flex gap-2">
        <button
          type="submit"
          className="inline-flex h-11 items-center rounded-lg bg-primary px-4 text-sm font-medium text-primary-foreground md:h-9"
        >
          {t('search')}
        </button>
        <Link
          href={basePath}
          className="inline-flex h-11 items-center rounded-lg border px-4 text-sm md:h-9"
        >
          {t('reset')}
        </Link>
      </div>
    </form>
  );
}

/** Liste de faits « libellé : valeur » d'une fiche. */
export function Facts({ items }: { items: { label: string; value: React.ReactNode }[] }) {
  return (
    <dl className="grid gap-x-6 gap-y-3 text-sm sm:grid-cols-2">
      {items.map((item) => (
        <div key={item.label}>
          <dt className="text-muted-foreground">{item.label}</dt>
          <dd className="mt-0.5 break-words">{item.value}</dd>
        </div>
      ))}
    </dl>
  );
}
