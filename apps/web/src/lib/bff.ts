import 'server-only';
import { NETWORK_PROBLEM, toProblem, type Problem } from '@agriconnect/shared';
import { NextResponse, type NextRequest } from 'next/server';
import type { z } from 'zod';
import { backendClient } from './backend';
import { isOriginAllowed } from './origin';
import { ACCESS_COOKIE, DEVICE_COOKIE, deviceCookie, validDeviceId } from './session-cookies';

/** Réponse JSON des route handlers du BFF : succès, ou `Problem` (code métier à traduire). */
export type BffResult<T = null> = { ok: true; data: T } | { ok: false; problem: Problem };

export function okResponse<T>(data: T, init?: ResponseInit) {
  return NextResponse.json<BffResult<T>>({ ok: true, data }, init);
}

export function problemResponse(problem: Problem, status = problem.status ?? 400) {
  // Seuls le code et les détails utiles (essais restants, délai, motif) sont renvoyés :
  // jamais le message ni la trace du backend.
  const { code, remainingAttempts, retryAfterSeconds, reason } = problem;
  const safe: Problem = { code };
  if (remainingAttempts !== undefined) safe.remainingAttempts = remainingAttempts;
  if (retryAfterSeconds !== undefined) safe.retryAfterSeconds = retryAfterSeconds;
  if (reason !== undefined) safe.reason = reason;
  return NextResponse.json<BffResult<never>>({ ok: false, problem: safe }, { status });
}

/** Contexte d'une requête du navigateur, transmis au backend. */
export function requestContext(request: NextRequest) {
  const forwardedFor = request.headers.get('x-forwarded-for')?.split(',')[0]?.trim() || undefined;
  const userAgent = request.headers.get('user-agent') ?? undefined;
  const accessToken = request.cookies.get(ACCESS_COOKIE)?.value || undefined;
  return {
    accessToken,
    api: (withToken = true) =>
      backendClient({
        ...(withToken && accessToken ? { accessToken } : {}),
        ...(forwardedFor ? { forwardedFor } : {}),
        ...(userAgent ? { userAgent } : {}),
      }),
  };
}

/**
 * `deviceId` du navigateur : celui du cookie, ou un nouveau UUID (à poser sur la réponse avec
 * `deviceCookie`).
 */
export function browserDeviceId(request: NextRequest): { deviceId: string; isNew: boolean } {
  const existing = validDeviceId(request.cookies.get(DEVICE_COOKIE)?.value);
  return existing
    ? { deviceId: existing, isNew: false }
    : { deviceId: crypto.randomUUID(), isNew: true };
}

export { deviceCookie };

/**
 * Enveloppe d'un route handler qui modifie l'état : vérifie l'en-tête Origin, valide le corps
 * JSON avec zod, convertit une coupure du backend en `NETWORK`. Le handler reçoit le corps validé.
 */
export function mutation<S extends z.ZodType, C = unknown>(
  schema: S | null,
  handler: (request: NextRequest, body: z.output<S>, context: C) => Promise<Response>,
) {
  return async (request: NextRequest, context: C): Promise<Response> => {
    if (!isOriginAllowed(request)) return problemResponse({ code: 'ORIGIN_REJECTED' }, 403);
    let body: z.output<S> = undefined as z.output<S>;
    if (schema) {
      const raw: unknown = await request.json().catch(() => undefined);
      const parsed = schema.safeParse(raw);
      if (!parsed.success) return problemResponse({ code: 'VALIDATION_FAILED' }, 400);
      body = parsed.data;
    }
    try {
      return await handler(request, body, context);
    } catch {
      return problemResponse(NETWORK_PROBLEM, 502);
    }
  };
}

/** Résultat d'un appel au backend → réponse du BFF (code métier conservé, rien d'autre). */
export function fromBackend<T>(
  result: { data?: T; error?: unknown; response: Response },
  onSuccess: (data: T) => Response,
): Response {
  if (result.response.ok) return onSuccess(result.data as T);
  return problemResponse(toProblem(result.response.status, result.error), result.response.status);
}
