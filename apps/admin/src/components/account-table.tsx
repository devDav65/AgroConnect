'use client';

import { createColumnHelper, tableFeatures, useTable } from '@tanstack/react-table';
import Link from 'next/link';
import { useTranslations } from 'next-intl';
import { useMemo } from 'react';
import type { components } from '@agriconnect/api-client';
import { Badge } from '@/components/ui/card';
import { dateTime, statusTone } from '@/lib/format';

type Account = components['schemas']['UserSummary'];

const features = tableFeatures({});
const helper = createColumnHelper<typeof features, Account>();

/** Liste de comptes (utilisateurs ou administrateurs) ; numéros déjà masqués par le serveur. */
export function AccountTable({
  accounts,
  basePath,
}: {
  accounts: Account[];
  basePath: '/users' | '/admins';
}) {
  const t = useTranslations('Users');
  const tRoles = useTranslations('Roles');
  const tStatus = useTranslations('AccountStatus');
  const tCommon = useTranslations('Common');

  const columns = useMemo(
    () =>
      helper.columns([
        helper.accessor('displayName', {
          header: t('name'),
          cell: (info) => (
            <Link
              href={`${basePath}/${info.row.original.id}`}
              className="font-medium underline-offset-4 hover:underline"
              aria-label={t('open', { name: info.getValue() ?? '' })}
            >
              {info.getValue()}
            </Link>
          ),
        }),
        helper.accessor('maskedPhone', {
          header: t('phone'),
          cell: (info) => (
            <span className="font-mono text-xs whitespace-nowrap">{info.getValue()}</span>
          ),
        }),
        helper.accessor('roles', {
          header: t('roles'),
          cell: (info) => (
            <span className="flex flex-wrap gap-1">
              {(info.getValue() ?? []).map((role) => (
                <Badge key={role}>{tRoles(role)}</Badge>
              ))}
            </span>
          ),
        }),
        helper.accessor('accountStatus', {
          header: t('status'),
          cell: (info) => {
            const status = info.getValue();
            return status ? <Badge tone={statusTone(status)}>{tStatus(status)}</Badge> : null;
          },
        }),
        helper.accessor('createdAt', {
          header: t('createdAt'),
          cell: (info) => (
            <span className="whitespace-nowrap">{dateTime(info.getValue(), tCommon('none'))}</span>
          ),
        }),
        helper.accessor('lastLoginAt', {
          header: t('lastLoginAt'),
          cell: (info) => (
            <span className="whitespace-nowrap">{dateTime(info.getValue(), tCommon('never'))}</span>
          ),
        }),
      ]),
    [t, tRoles, tStatus, tCommon, basePath],
  );
  const table = useTable({ features, columns, data: accounts });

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
