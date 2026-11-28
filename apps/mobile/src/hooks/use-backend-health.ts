import { useQuery } from '@tanstack/react-query';
import { useNetworkState } from 'expo-network';
import { API_URL } from '@/config';

export type HealthState = 'checking' | 'up' | 'down' | 'unreachable' | 'offline';

const TIMEOUT_MS = 5000;

class UnreachableError extends Error {}

async function fetchHealth(querySignal: AbortSignal): Promise<'up' | 'down'> {
  // AbortController manuel : AbortSignal.timeout/any ne sont pas garantis sur React Native.
  const controller = new AbortController();
  const abort = () => controller.abort();
  const timeout = setTimeout(abort, TIMEOUT_MS);
  querySignal.addEventListener('abort', abort);
  let response: Response;
  try {
    response = await fetch(`${API_URL}/actuator/health`, {
      headers: { Accept: 'application/json' },
      signal: controller.signal,
    });
  } catch {
    throw new UnreachableError();
  } finally {
    clearTimeout(timeout);
    querySignal.removeEventListener('abort', abort);
  }
  const body: unknown = await response.json().catch(() => null);
  const isUp =
    response.ok &&
    typeof body === 'object' &&
    body !== null &&
    'status' in body &&
    body.status === 'UP';
  return isUp ? 'up' : 'down';
}

/** Interroge /actuator/health du backend et tient compte de l'état du réseau. */
export function useBackendHealth() {
  const network = useNetworkState();
  const query = useQuery({
    queryKey: ['backend-health', API_URL],
    queryFn: ({ signal }) => fetchHealth(signal),
    retry: false,
    gcTime: 0,
  });

  let state: HealthState;
  if (network.isConnected === false) {
    state = 'offline';
  } else if (query.isFetching) {
    state = 'checking';
  } else if (query.isError) {
    state = 'unreachable';
  } else {
    state = query.data ?? 'checking';
  }

  return { state, retry: () => void query.refetch(), apiUrl: API_URL };
}
