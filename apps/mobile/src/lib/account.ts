import type { components } from '@agriconnect/api-client';
import type { Problem } from '@agriconnect/shared';
import { useQuery } from '@tanstack/react-query';
import { api, call } from '@/api/client';

export type Me = components['schemas']['MeResponse'];
export type Session = components['schemas']['SessionResponse'];

/** Erreur portant un `Problem` (pour TanStack Query, qui attend une exception). */
export class ProblemError extends Error {
  constructor(readonly problem: Problem) {
    super(problem.code);
  }
}

export async function unwrap<T>(request: Parameters<typeof call<T>>[0]): Promise<T> {
  const result = await call<T>(request);
  if (!result.ok) throw new ProblemError(result.problem);
  return result.data;
}

export const meQueryKey = ['me'] as const;
export const sessionsQueryKey = ['me', 'sessions'] as const;

export function useMe() {
  return useQuery({ queryKey: meQueryKey, queryFn: () => unwrap(() => api.GET('/api/v1/me')) });
}

export function useSessions() {
  return useQuery({
    queryKey: sessionsQueryKey,
    queryFn: () => unwrap(() => api.GET('/api/v1/me/sessions')),
  });
}

export function problemOf(error: unknown): Problem {
  return error instanceof ProblemError ? error.problem : { code: 'UNKNOWN' };
}
