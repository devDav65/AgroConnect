'use client';

import { OTP_LENGTH } from '@agriconnect/shared';
import { Input } from '@/components/ui/input';

/**
 * Code reçu par SMS : un seul grand champ numérique (remplissage automatique du SMS sur
 * mobile via `autocomplete="one-time-code"`, collage accepté).
 */
export function OtpField({
  id,
  value,
  onChange,
  ...aria
}: {
  id: string;
  value: string;
  onChange: (value: string) => void;
  'aria-invalid'?: boolean;
  'aria-describedby'?: string;
}) {
  return (
    <Input
      id={id}
      value={value}
      onChange={(event) => onChange(event.target.value.replace(/\D/g, '').slice(0, OTP_LENGTH))}
      inputMode="numeric"
      autoComplete="one-time-code"
      pattern="[0-9]*"
      maxLength={OTP_LENGTH}
      autoFocus
      className="h-16 max-w-xs text-center font-mono text-3xl tracking-[0.5em]"
      {...aria}
    />
  );
}
