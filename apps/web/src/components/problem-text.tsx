'use client';

import type { Problem } from '@agriconnect/shared';
import { useProblemMessage } from '@/components/problem-alert';

export function ProblemText({ problem }: { problem: Problem }) {
  return <p>{useProblemMessage()(problem)}</p>;
}
