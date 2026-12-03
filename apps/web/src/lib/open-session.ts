import 'server-only';
import type { components } from '@agriconnect/api-client';
import { NextResponse } from 'next/server';
import type { BffResult } from './bff';
import { deviceCookie, tokenCookies } from './session-cookies';

/** Réponse de connexion ou d'inscription : jetons en cookies httpOnly, jamais dans le corps. */
export function sessionResponse(
  tokens: components['schemas']['TokenResponse'],
  device: { deviceId: string; isNew: boolean },
) {
  const response = NextResponse.json<BffResult>({ ok: true, data: null });
  for (const cookie of tokenCookies(tokens, Date.now())) response.cookies.set(cookie);
  if (device.isNew) response.cookies.set(deviceCookie(device.deviceId));
  return response;
}
