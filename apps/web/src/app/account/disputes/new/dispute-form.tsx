'use client';

import { DISPUTE_DESCRIPTION_MAX_LENGTH, disputeSchema, type Problem } from '@agriconnect/shared';
import { useRouter } from 'next/navigation';
import { useTranslations } from 'next-intl';
import { useState } from 'react';
import { useIsOffline } from '@/components/network-banner';
import { ProblemAlert, useFieldError } from '@/components/problem-alert';
import { Alert } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import { FormField } from '@/components/ui/input';
import { callBff } from '@/lib/client-api';

/** Description de 10 à 1 000 caractères, lue par le support et l'autre partie. En ligne seulement. */
export function DisputeForm({ orderId }: { orderId: string }) {
  const t = useTranslations('Dispute');
  const fieldError = useFieldError();
  const router = useRouter();
  const offline = useIsOffline();
  const [description, setDescription] = useState('');
  const [error, setError] = useState<string | undefined>();
  const [pending, setPending] = useState(false);
  const [problem, setProblem] = useState<Problem | null>(null);

  async function submit(event: React.FormEvent) {
    event.preventDefault();
    const parsed = disputeSchema.safeParse({ description });
    if (!parsed.success) {
      setError(fieldError(parsed.error.issues[0]?.message));
      return;
    }
    setError(undefined);
    setProblem(null);
    setPending(true);
    const result = await callBff<{ id: string }>(
      `/api/me/orders/${encodeURIComponent(orderId)}/disputes`,
      'POST',
      parsed.data,
    );
    setPending(false);
    if (!result.ok) {
      setProblem(result.problem);
      return;
    }
    router.push(`/account/disputes/${result.data.id}?created=1`);
  }

  return (
    <form className="flex flex-col gap-4" noValidate onSubmit={(event) => void submit(event)}>
      {offline ? <Alert tone="offline">{t('offline')}</Alert> : null}
      <FormField
        id="description"
        label={t('description')}
        hint={t('descriptionHint')}
        error={error}
      >
        {(aria) => (
          <textarea
            {...aria}
            value={description}
            onChange={(event) => setDescription(event.target.value)}
            rows={6}
            maxLength={DISPUTE_DESCRIPTION_MAX_LENGTH}
            className="w-full rounded-lg border-[1.5px] border-input bg-card p-3 text-base outline-none focus-visible:border-ring focus-visible:ring-3 focus-visible:ring-ring/30 aria-invalid:border-destructive"
          />
        )}
      </FormField>
      <p className="text-sm text-muted-foreground">
        {description.length} / {DISPUTE_DESCRIPTION_MAX_LENGTH}
      </p>
      <ProblemAlert problem={problem} />
      <Button
        type="submit"
        className="self-start"
        disabled={offline || pending}
        aria-busy={pending}
      >
        {t('send')}
      </Button>
    </form>
  );
}
