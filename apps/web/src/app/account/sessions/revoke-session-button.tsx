'use client';

import type { Problem } from '@agriconnect/shared';
import { useRouter } from 'next/navigation';
import { useState } from 'react';
import { useIsOffline } from '@/components/network-banner';
import { ProblemAlert } from '@/components/problem-alert';
import { Button } from '@/components/ui/button';
import { callBff } from '@/lib/client-api';

export function RevokeSessionButton({ sessionId, label }: { sessionId: string; label: string }) {
  const router = useRouter();
  const offline = useIsOffline();
  const [pending, setPending] = useState(false);
  const [problem, setProblem] = useState<Problem | null>(null);
  return (
    <div className="flex flex-col gap-2 sm:items-end">
      <Button
        variant="outline"
        disabled={pending || offline}
        aria-busy={pending}
        onClick={async () => {
          setPending(true);
          setProblem(null);
          const result = await callBff(
            `/api/me/sessions/${encodeURIComponent(sessionId)}`,
            'DELETE',
          );
          setPending(false);
          // Déjà fermée : même résultat pour l'utilisateur.
          if (result.ok || result.problem.code === 'SESSION_NOT_FOUND') router.refresh();
          else setProblem(result.problem);
        }}
      >
        {label}
      </Button>
      <ProblemAlert problem={problem} />
    </div>
  );
}
