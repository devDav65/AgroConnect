'use client';

import { zodResolver } from '@hookform/resolvers/zod';
import { useTranslations } from 'next-intl';
import { useState, useTransition } from 'react';
import { useForm } from 'react-hook-form';
import type { z } from 'zod';
import { Button } from '@/components/ui/button';
import { Alert } from '@/components/ui/card';
import { Dialog } from '@/components/ui/dialog';
import { Field, Textarea } from '@/components/ui/input';
import { reasonSchema, type ActionResult } from '@/lib/schemas';
import { useActionError, useFieldError } from '@/lib/use-action-error';

/**
 * Bouton qui ouvre une confirmation ; avec `withReason`, un texte validé par `schema` (par défaut
 * un motif de 3 à 500 caractères) est transmis à l'action.
 */
export function ConfirmAction({
  label,
  title,
  description,
  withReason = true,
  destructive = false,
  schema = reasonSchema,
  reasonLabel,
  maxLength = 500,
  action,
}: {
  label: string;
  title: string;
  description: string;
  withReason?: boolean;
  destructive?: boolean;
  /** Schéma du champ `reason` (motif, note ou conclusion). */
  schema?: z.ZodType<{ reason: string }, { reason: string }>;
  reasonLabel?: string;
  maxLength?: number;
  action: (reason: string) => Promise<ActionResult<unknown>>;
}) {
  const t = useTranslations('Users');
  const tCommon = useTranslations('Common');
  const toMessage = useActionError();
  const fieldError = useFieldError();
  const [open, setOpen] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [pending, startTransition] = useTransition();
  const form = useForm<{ reason: string }>({
    resolver: withReason ? zodResolver(schema) : undefined,
    defaultValues: { reason: '' },
  });

  const submit = form.handleSubmit(({ reason }) =>
    startTransition(async () => {
      setError(null);
      try {
        const result = await action(reason);
        if (result.ok) {
          setOpen(false);
          form.reset();
        } else {
          setError(toMessage(result));
        }
      } catch {
        setError(tCommon('offline'));
      }
    }),
  );

  return (
    <>
      <Button
        variant={destructive ? 'destructive' : 'outline'}
        className="h-11 md:h-9"
        onClick={() => setOpen(true)}
      >
        {label}
      </Button>
      <Dialog open={open} onOpenChange={setOpen} title={title} description={description}>
        <form noValidate onSubmit={submit} className="flex flex-col gap-4">
          {error ? <Alert>{error}</Alert> : null}
          {withReason ? (
            <Field
              id="reason"
              label={reasonLabel ?? t('reason')}
              error={fieldError(form.formState.errors.reason?.message)}
            >
              <Textarea
                id="reason"
                maxLength={maxLength}
                aria-invalid={!!form.formState.errors.reason}
                aria-describedby={form.formState.errors.reason ? 'reason-error' : undefined}
                {...form.register('reason')}
              />
            </Field>
          ) : null}
          <div className="flex justify-end gap-2">
            <Button
              type="button"
              variant="ghost"
              className="h-11 md:h-9"
              onClick={() => setOpen(false)}
            >
              {tCommon('cancel')}
            </Button>
            <Button
              type="submit"
              variant={destructive ? 'destructive' : 'default'}
              disabled={pending}
              className="h-11 md:h-9"
            >
              {tCommon('confirm')}
            </Button>
          </div>
        </form>
      </Dialog>
    </>
  );
}
