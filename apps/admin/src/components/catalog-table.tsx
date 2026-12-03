'use client';

import { createColumnHelper, tableFeatures, useTable } from '@tanstack/react-table';
import { useTranslations } from 'next-intl';
import { useMemo } from 'react';
import { setCatalogItemActiveAction } from '@/app/(app)/catalog/actions';
import {
  CatalogItemDialog,
  type CatalogItem,
  type CategoryOption,
} from '@/components/catalog-item-dialog';
import { ConfirmAction } from '@/components/reason-dialog';
import { Badge } from '@/components/ui/card';
import type { CatalogKind } from '@/lib/schemas';

/** Ligne d'un référentiel ; `detail` : colonne propre au type (catégorie, facteur, nombre de produits). */
export type CatalogRow = CatalogItem & {
  active: boolean;
  names: { fr: string; ee?: string; kbp?: string };
  detail: string;
};

const features = tableFeatures({});
const helper = createColumnHelper<typeof features, CatalogRow>();

export function CatalogTable({
  kind,
  rows,
  detailHeader,
  categories,
}: {
  kind: CatalogKind;
  rows: CatalogRow[];
  detailHeader: string;
  categories?: CategoryOption[];
}) {
  const t = useTranslations('Catalog');

  const columns = useMemo(
    () =>
      helper.columns([
        helper.accessor('code', {
          header: t('code'),
          cell: (info) => <span className="font-mono text-xs">{info.getValue()}</span>,
        }),
        helper.accessor('names', {
          header: t('name'),
          cell: (info) => {
            const names = info.getValue();
            const missing = [names.ee ? null : t('nameEe'), names.kbp ? null : t('nameKbp')].filter(
              (value) => value !== null,
            );
            return (
              <span className="flex flex-col">
                <span className="font-medium">{names.fr}</span>
                {missing.length > 0 ? (
                  <span className="text-xs text-muted-foreground">
                    {t('missingTranslations', { languages: missing.join(', ') })}
                  </span>
                ) : null}
              </span>
            );
          },
        }),
        helper.accessor('detail', { header: detailHeader }),
        helper.accessor((row) => row.values.sortOrder, {
          id: 'sortOrder',
          header: t('sortOrder'),
        }),
        helper.accessor('active', {
          header: t('status'),
          cell: (info) =>
            info.getValue() ? (
              <Badge tone="success">{t('active')}</Badge>
            ) : (
              <Badge tone="neutral">{t('inactive')}</Badge>
            ),
        }),
        helper.display({
          id: 'actions',
          header: () => <span className="sr-only">{t('actions')}</span>,
          cell: (info) => {
            const row = info.row.original;
            return (
              <span className="flex flex-wrap justify-end gap-2">
                <CatalogItemDialog kind={kind} item={row} categories={categories} />
                <ConfirmAction
                  withReason={false}
                  destructive={row.active}
                  label={row.active ? t('deactivate') : t('activate')}
                  title={
                    row.active
                      ? t('deactivateTitle', { name: row.names.fr })
                      : t('activateTitle', { name: row.names.fr })
                  }
                  description={
                    row.active ? t(`deactivateDescription_${kind}`) : t('activateDescription')
                  }
                  action={() => setCatalogItemActiveAction(kind, row.key, !row.active)}
                />
              </span>
            );
          },
        }),
      ]),
    [t, kind, detailHeader, categories],
  );
  const table = useTable({ features, columns, data: rows });

  return (
    <div className="overflow-x-auto rounded-xl border">
      <table className="w-full text-sm">
        <thead className="bg-muted/50">
          {table.getHeaderGroups().map((group) => (
            <tr key={group.id}>
              {group.headers.map((header) => (
                <th key={header.id} scope="col" className="px-3 py-2 text-left font-medium">
                  {header.isPlaceholder ? null : <table.FlexRender header={header} />}
                </th>
              ))}
            </tr>
          ))}
        </thead>
        <tbody>
          {table.getRowModel().rows.map((row) => (
            <tr key={row.id} className="border-t">
              {row.getAllCells().map((cell) => (
                <td key={cell.id} className="px-3 py-2 align-top">
                  <table.FlexRender cell={cell} />
                </td>
              ))}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
