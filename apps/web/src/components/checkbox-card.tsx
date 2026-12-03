'use client';

import type { ReactNode } from 'react';
import { cn } from '@/lib/utils';

/** Case à cocher en carte : toute la carte est cliquable, libellé et explication visibles. */
export function CheckboxCard({
  checked,
  onChange,
  label,
  description,
  icon,
  type = 'checkbox',
  name,
  disabled,
}: {
  checked: boolean;
  onChange: (checked: boolean) => void;
  label: string;
  description?: string;
  icon?: ReactNode;
  type?: 'checkbox' | 'radio';
  name?: string;
  disabled?: boolean;
}) {
  return (
    <label
      className={cn(
        'flex min-h-16 cursor-pointer items-center gap-4 rounded-2xl border-2 border-input bg-card p-4 transition-colors has-focus-visible:ring-3 has-focus-visible:ring-ring/30',
        checked && 'border-primary bg-success-soft',
        disabled && 'cursor-not-allowed border-border bg-background opacity-70',
      )}
    >
      {icon ? (
        <span aria-hidden className="text-secondary-foreground">
          {icon}
        </span>
      ) : null}
      <span className="flex flex-1 flex-col gap-0.5">
        <span className="font-semibold">{label}</span>
        {description ? <span className="text-sm text-muted-foreground">{description}</span> : null}
      </span>
      <input
        type={type}
        name={name}
        checked={checked}
        disabled={disabled}
        onChange={(event) => onChange(event.target.checked)}
        className="size-6 shrink-0 accent-primary"
      />
    </label>
  );
}
