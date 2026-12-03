'use client';

import type { Problem } from '@agriconnect/shared';
import { useRouter } from 'next/navigation';
import { useTranslations } from 'next-intl';
import { useState } from 'react';
import { useIsOffline } from '@/components/network-banner';
import { ProblemAlert } from '@/components/problem-alert';
import { Button } from '@/components/ui/button';
import { callBff } from '@/lib/client-api';

type Action = 'accept' | 'decline' | 'cancel' | 'close';

/** Boutons d'action ; refuser, retirer et fermer demandent une confirmation. */
export function RequestActions({ id, actions }: { id: string; actions: Action[] }) {
  const t = useTranslations('Requests');
  const router = useRouter();
  const offline = useIsOffline();
  const [pending, setPending] = useState<Action | null>(null);
  const [problem, setProblem] = useState<Problem | null>(null);
  if (actions.length === 0) return null;

  async function run(action: Action) {
    if (action !== 'accept' && !window.confirm(t(`confirm.${action}`))) return;
    setPending(action);
    setProblem(null);
    // « Fermer un besoin » = annuler côté API.
    const endpoint = action === 'close' ? 'cancel' : action;
    const result = await callBff(
      `/api/me/purchase-requests/${encodeURIComponent(id)}/${endpoint}`,
      'POST',
    );
    setPending(null);
    if (!result.ok) setProblem(result.problem);
    // Succès, ou statut changé entre-temps : on affiche l'état réel.
    router.refresh();
  }

  return (
    <div className="flex flex-col gap-3">
      <ProblemAlert problem={problem} />
      <div className="flex flex-wrap gap-3">
        {actions.map((action) => (
          <Button
            key={action}
            variant={action === 'accept' ? 'default' : 'outline'}
            disabled={offline || pending !== null}
            aria-busy={pending === action}
            onClick={() => void run(action)}
          >
            {t(`actions.${action}`)}
          </Button>
        ))}
      </div>
    </div>
  );
}
