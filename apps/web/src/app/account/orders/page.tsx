import type { Metadata } from 'next';
import Link from 'next/link';
import { getTranslations } from 'next-intl/server';
import { ProblemText } from '@/components/problem-text';
import { EmptyState, ErrorState } from '@/components/states';
import { OrderList } from '@/components/trade-card';
import { getMe } from '@/lib/account';
import { getCatalog } from '@/lib/listings';
import { getMyOrders } from '@/lib/trade';
import { cn } from '@/lib/utils';

export async function generateMetadata(): Promise<Metadata> {
  const t = await getTranslations('Trade');
  return { title: t('order.mine') };
}

/** Mes commandes : achats (`?side=BUYER`, défaut) ou ventes (`?side=SELLER`). */
export default async function OrdersPage({ searchParams }: PageProps<'/account/orders'>) {
  const query = await searchParams;
  const me = await getMe();
  const roles = me.ok ? (me.data.roles ?? []) : [];
  const side =
    query.side === 'SELLER' || (query.side !== 'BUYER' && !roles.includes('BUYER'))
      ? 'SELLER'
      : 'BUYER';
  const [t, catalog, orders] = await Promise.all([
    getTranslations('Trade'),
    getCatalog(),
    getMyOrders(side),
  ]);
  const sides = [
    { value: 'BUYER', label: t('order.purchases') },
    { value: 'SELLER', label: t('order.sales') },
  ] as const;
  return (
    <>
      <h1 className="text-2xl font-bold tracking-tight sm:text-3xl">{t('order.mine')}</h1>
      {roles.includes('BUYER') && roles.includes('PRODUCER') ? (
        <nav aria-label={t('order.side')}>
          <ul className="flex flex-wrap gap-2">
            {sides.map((item) => (
              <li key={item.value}>
                <Link
                  href={`/account/orders?side=${item.value}`}
                  aria-current={side === item.value ? 'page' : undefined}
                  className={cn(
                    'inline-flex min-h-12 items-center rounded-full border px-4 font-medium hover:bg-accent',
                    side === item.value && 'border-primary bg-accent text-accent-foreground',
                  )}
                >
                  {item.label}
                </Link>
              </li>
            ))}
          </ul>
        </nav>
      ) : null}
      {!orders.ok ? (
        <ErrorState title={t('order.loadError')}>
          <ProblemText problem={orders.problem} />
        </ErrorState>
      ) : (orders.data.items ?? []).length === 0 ? (
        <EmptyState title={side === 'BUYER' ? t('order.purchasesEmpty') : t('order.salesEmpty')}>
          {t('order.emptyHint')}
        </EmptyState>
      ) : (
        <OrderList orders={orders.data.items ?? []} catalog={catalog} />
      )}
    </>
  );
}
