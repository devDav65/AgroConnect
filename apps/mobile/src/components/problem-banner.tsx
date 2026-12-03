import type { Problem } from '@agriconnect/shared';
import { useProblemMessage } from '@/lib/problem-message';
import { Banner } from './ui';

/** Erreur d'un appel à l'API, traduite par code métier. */
export function ProblemBanner({ problem }: { problem: Problem | null | undefined }) {
  const message = useProblemMessage();
  if (!problem) return null;
  return <Banner tone="danger" message={message(problem)} testID="problem-banner" />;
}
