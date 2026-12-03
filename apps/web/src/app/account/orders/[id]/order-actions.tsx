'use client';

import {
  cancelOrderSchema,
  ORDER_ACTION_PATHS,
  ORDER_CANCEL_REASON_MAX_LENGTH,
  type OrderAction,
  type Problem,
} from '@agriconnect/shared';
import { useRouter } from 'next/navigation';
import { useTranslations } from 'next-intl';
import { useState } from 'react';
import { useIsOffline } from '@/components/network-banner';
import { ProblemAlert, useFieldError } from '@/components/problem-alert';
import { Button } from '@/components/ui/button';
import { FormField } from '@/components/ui/input';
import { callBff } from '@/lib/client-api';

/**
 * Actions possibles sur une commande. Les déclarations (livraison, réception, paiement)
 * demandent une confirmation ; l'annulation demande un motif. La page est rechargée ensuite pour
 * afficher l'état réel renvoyé par le serveur.
 */
export function OrderActions({
  id,
  version,
  actions,
}: {
  id: string;
  version: number;
  actions: OrderAction[];
}) {
  const t = useTranslations('Trade');
  const tc = useTranslations('Common');
  const fieldError = useFieldError();
  const router = useRouter();
  const offline = useIsOffline();
  const [pending, setPending] = useState<OrderAction | null>(null);
  const [problem, setProblem] = useState<Problem | null>(null);
  const [cancelling, setCancelling] = useState(false);
  const [reason, setReason] = useState('');
  const [reasonError, setReasonError] = useState<string | undefined>();
  if (actions.length === 0) return null;

  async function run(action: OrderAction, cancelReason?: string) {
    setPending(action);
    setProblem(null);
    const result = await callBff(
      `/api/me/orders/${encodeURIComponent(id)}/${ORDER_ACTION_PATHS[action]}`,
      'POST',
      { version, ...(cancelReason ? { reason: cancelReason } : {}) },
    );
    setPending(null);
    if (!result.ok) setProblem(result.problem);
    else setCancelling(false);
    router.refresh();
  }

  function start(action: OrderAction) {
    if (action === 'cancel') {
      setProblem(null);
      setCancelling(true);
      return;
    }
    if (window.confirm(t(`order.confirm.${action}`))) void run(action);
  }

  function submitCancel(event: React.FormEvent) {
    event.preventDefault();
    const parsed = cancelOrderSchema.safeParse({ reason });
    if (!parsed.success) {
      setReasonError(fieldError(parsed.error.issues[0]?.message));
      return;
    }
    setReasonError(undefined);
    void run('cancel', parsed.data.reason);
  }

  return (
    <div className="flex flex-col gap-3">
      <ProblemAlert problem={problem} />
      {cancelling ? (
        <form className="flex flex-col gap-3" noValidate onSubmit={submitCancel}>
          <FormField
            id="cancelReason"
            label={t('order.cancelReason')}
            hint={t('order.cancelReasonHint')}
            error={reasonError}
          >
            {(aria) => (
              <textarea
                {...aria}
                value={reason}
                onChange={(event) => setReason(event.target.value)}
                rows={3}
                maxLength={ORDER_CANCEL_REASON_MAX_LENGTH}
                className="w-full rounded-lg border-[1.5px] border-input bg-card p-3 text-base outline-none focus-visible:border-ring focus-visible:ring-3 focus-visible:ring-ring/30 aria-invalid:border-destructive"
              />
            )}
          </FormField>
          <div className="flex flex-wrap gap-3">
            <Button
              type="submit"
              variant="destructive"
              disabled={offline || pending !== null}
              aria-busy={pending === 'cancel'}
            >
              {t('order.actions.cancel')}
            </Button>
            <Button type="button" variant="ghost" onClick={() => setCancelling(false)}>
              {tc('back')}
            </Button>
          </div>
        </form>
      ) : (
        <div className="flex flex-wrap gap-3">
          {actions.map((action) => (
            <Button
              key={action}
              variant={action === 'cancel' ? 'ghost' : 'default'}
              disabled={offline || pending !== null}
              aria-busy={pending === action}
              onClick={() => start(action)}
            >
              {t(`order.actions.${action}`)}
            </Button>
          ))}
        </div>
      )}
    </div>
  );
}
