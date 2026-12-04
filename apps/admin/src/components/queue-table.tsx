'use client';

import { createColumnHelper, tableFeatures, useTable } from '@tanstack/react-table';
import Link from 'next/link';
import { useMemo } from 'react';
import { Badge } from '@/components/ui/card';

/** Cellule déjà traduite et formatée par la page serveur. */
export type QueueCell = {
  text: string;
  /** Affichée comme un badge de statut. */
  tone?: 'neutral' | 'success' | 'warning' | 'danger';
};

export type QueueRow = {
  id: string;
  href: string;
  /** Libellé accessible du lien de la première colonne. */
  linkLabel: string;
  cells: QueueCell[];
};

const features = tableFeatures({});
const helper = createColumnHelper<typeof features, QueueRow>();

function Cell({ cell }: { cell: QueueCell | undefined }) {
  if (!cell) return null;
  if (cell.tone) return <Badge tone={cell.tone}>{cell.text}</Badge>;
  return <span>{cell.text}</span>;
}

/**
 * File de modération (vérifications, signalements, litiges) : la première colonne ouvre la fiche.
 */
export function QueueTable({ headers, rows }: { headers: string[]; rows: QueueRow[] }) {
  const columns = useMemo(
    () =>
      helper.columns(
        headers.map((header, index) =>
          helper.accessor((row) => row.cells[index]?.text ?? '', {
            id: `c${index}`,
            header,
            cell: (info) =>
              index === 0 ? (
                <Link
                  href={info.row.original.href}
                  aria-label={info.row.original.linkLabel}
                  className="font-medium underline-offset-4 hover:underline"
                >
                  {info.getValue()}
                </Link>
              ) : (
                <Cell cell={info.row.original.cells[index]} />
              ),
          }),
        ),
      ),
    [headers],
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
                <td key={cell.id} className="px-3 py-2 align-top whitespace-nowrap">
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
