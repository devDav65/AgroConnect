'use server';

import { cookies } from 'next/headers';
import { redirect } from 'next/navigation';
import QRCode from 'qrcode';
import { backendClient } from '@/lib/backend';
import { clientIp } from '@/lib/admin-session';
import { loginSchema, mfaCodeSchema, newPasswordSchema, type ActionResult } from '@/lib/schemas';
import {
  ACCESS_COOKIE,
  CHALLENGE_COOKIE,
  CHALLENGE_MAX_AGE_SECONDS,
  REFRESH_COOKIE,
  baseCookie,
  tokenCookies,
  type TokenPair,
} from '@/lib/session-cookies';

type Step = 'CHANGE_PASSWORD' | 'ENROLL_MFA' | 'VERIFY_MFA';

const STEP_PATHS: Record<Step, string> = {
  CHANGE_PASSWORD: '/login/password',
  ENROLL_MFA: '/login/mfa/enroll',
  VERIFY_MFA: '/login/mfa',
};

/** Seules des pages internes du back-office sont acceptées comme destination après connexion. */
function safeNext(next: unknown): string {
  return typeof next === 'string' &&
    next.startsWith('/') &&
    !next.startsWith('//') &&
    !next.startsWith('/login')
    ? next
    : '/';
}

function failure(
  error: unknown,
  status: number,
): { ok: false; code: string; remainingAttempts?: number } {
  const problem = (error ?? {}) as { code?: unknown; remainingAttempts?: unknown };
  return {
    ok: false,
    code:
      typeof problem.code === 'string'
        ? problem.code
        : status >= 500
          ? 'INTERNAL_ERROR'
          : 'UNKNOWN',
    remainingAttempts:
      typeof problem.remainingAttempts === 'number' ? problem.remainingAttempts : undefined,
  };
}

async function api() {
  return backendClient(undefined, await clientIp());
}

async function challenge(): Promise<string | undefined> {
  return (await cookies()).get(CHALLENGE_COOKIE)?.value;
}

async function storeChallenge(token: string | undefined) {
  (await cookies()).set({
    name: CHALLENGE_COOKIE,
    value: token ?? '',
    ...baseCookie,
    maxAge: CHALLENGE_MAX_AGE_SECONDS,
  });
}

async function openSession(tokens: TokenPair | undefined) {
  const store = await cookies();
  store.delete(CHALLENGE_COOKIE);
  for (const cookie of tokenCookies(tokens ?? {}, Date.now())) store.set(cookie);
}

export async function loginAction(input: {
  phone: string;
  password: string;
  next?: string;
}): Promise<ActionResult> {
  const parsed = loginSchema.safeParse(input);
  if (!parsed.success) return { ok: false, code: 'VALIDATION_FAILED' };
  const { data, error, response } = await (
    await api()
  ).POST('/api/v1/admin/auth/login', { body: parsed.data });
  if (!data?.challengeToken || !data.nextStep) return failure(error, response.status);
  await storeChallenge(data.challengeToken);
  const destination = STEP_PATHS[data.nextStep];
  redirect(`${destination}?next=${encodeURIComponent(safeNext(input.next))}`);
}

export async function replacePasswordAction(input: {
  newPassword: string;
  confirmation: string;
  next?: string;
}): Promise<ActionResult> {
  const parsed = newPasswordSchema.safeParse(input);
  if (!parsed.success) return { ok: false, code: 'VALIDATION_FAILED' };
  const challengeToken = await challenge();
  if (!challengeToken) return { ok: false, code: 'ADMIN_CHALLENGE_INVALID' };
  const { data, error, response } = await (
    await api()
  ).POST('/api/v1/admin/auth/password', {
    body: { challengeToken, newPassword: parsed.data.newPassword },
  });
  if (!data?.challengeToken || !data.nextStep) return failure(error, response.status);
  await storeChallenge(data.challengeToken);
  redirect(`${STEP_PATHS[data.nextStep]}?next=${encodeURIComponent(safeNext(input.next))}`);
}

export type Enrollment = { otpauthUri: string; secret: string; qrCode: string };

/** Nouveau secret TOTP et son QR code (SVG en data URI, généré côté serveur). */
export async function startEnrollmentAction(): Promise<ActionResult<Enrollment>> {
  const challengeToken = await challenge();
  if (!challengeToken) return { ok: false, code: 'ADMIN_CHALLENGE_INVALID' };
  const { data, error, response } = await (
    await api()
  ).POST('/api/v1/admin/auth/mfa/enrollment', {
    body: { challengeToken },
  });
  if (!data?.otpauthUri || !data.secret) return failure(error, response.status);
  const svg = await QRCode.toString(data.otpauthUri, {
    type: 'svg',
    errorCorrectionLevel: 'M',
    margin: 1,
  });
  return {
    ok: true,
    data: {
      otpauthUri: data.otpauthUri,
      secret: data.secret,
      qrCode: `data:image/svg+xml;base64,${Buffer.from(svg).toString('base64')}`,
    },
  };
}

/** Premier code : la session s'ouvre et les codes de secours sont renvoyés une seule fois. */
export async function confirmEnrollmentAction(input: {
  code: string;
}): Promise<ActionResult<string[]>> {
  const parsed = mfaCodeSchema.safeParse(input);
  if (!parsed.success) return { ok: false, code: 'VALIDATION_FAILED' };
  const challengeToken = await challenge();
  if (!challengeToken) return { ok: false, code: 'ADMIN_CHALLENGE_INVALID' };
  const { data, error, response } = await (
    await api()
  ).POST('/api/v1/admin/auth/mfa/enrollment/confirm', {
    body: { challengeToken, code: parsed.data.code },
  });
  if (!data?.tokens) return failure(error, response.status);
  await openSession(data.tokens);
  return { ok: true, data: data.backupCodes ?? [] };
}

export async function verifyMfaAction(input: {
  code: string;
  next?: string;
}): Promise<ActionResult> {
  const parsed = mfaCodeSchema.safeParse(input);
  if (!parsed.success) return { ok: false, code: 'VALIDATION_FAILED' };
  const challengeToken = await challenge();
  if (!challengeToken) return { ok: false, code: 'ADMIN_CHALLENGE_INVALID' };
  const { data, error, response } = await (
    await api()
  ).POST('/api/v1/admin/auth/mfa/verify', {
    body: { challengeToken, code: parsed.data.code },
  });
  if (!data?.accessToken) return failure(error, response.status);
  await openSession(data);
  redirect(safeNext(input.next));
}

export async function logoutAction(): Promise<void> {
  const store = await cookies();
  const token = store.get(ACCESS_COOKIE)?.value;
  if (token) {
    await backendClient(token, await clientIp()).POST('/api/v1/admin/auth/logout');
  }
  store.delete(ACCESS_COOKIE);
  store.delete(REFRESH_COOKIE);
  store.delete(CHALLENGE_COOKIE);
  redirect('/login');
}
