import Link from 'next/link';
import { getTranslations } from 'next-intl/server';

/** Pagination par liens (fonctionne sans JavaScript), en conservant les filtres de l'URL. */
export async function Pagination({
  basePath,
  params,
  page,
  totalPages,
  totalElements,
}: {
  basePath: string;
  params: Record<string, string | undefined>;
  page: number;
  totalPages: number;
  totalElements: number;
}) {
  const t = await getTranslations('Common');
  const href = (target: number) => {
    const query = new URLSearchParams();
    for (const [key, value] of Object.entries(params)) if (value) query.set(key, value);
    query.set('page', String(target));
    return `${basePath}?${query.toString()}`;
  };
  const linkClass =
    'inline-flex h-11 items-center rounded-lg border px-4 text-sm hover:bg-muted md:h-9';
  return (
    <nav
      aria-label={t('pageOf', { page: page + 1, total: Math.max(totalPages, 1) })}
      className="mt-4 flex flex-wrap items-center justify-between gap-3"
    >
      <p className="text-sm text-muted-foreground">
        {t('results', { count: totalElements })} ·{' '}
        {t('pageOf', { page: page + 1, total: Math.max(totalPages, 1) })}
      </p>
      <div className="flex gap-2">
        {page > 0 ? (
          <Link className={linkClass} href={href(page - 1)}>
            {t('previous')}
          </Link>
        ) : null}
        {page + 1 < totalPages ? (
          <Link className={linkClass} href={href(page + 1)}>
            {t('next')}
          </Link>
        ) : null}
      </div>
    </nav>
  );
}
