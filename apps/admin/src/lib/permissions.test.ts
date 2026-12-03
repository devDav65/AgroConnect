import { describe, expect, it } from 'vitest';
import { navigationFor } from './permissions';
import {
  createAdminSchema,
  loginSchema,
  mfaCodeSchema,
  newPasswordSchema,
  reasonSchema,
} from './schemas';

describe('navigation', () => {
  it('shows developed sections by permission and future ones disabled', () => {
    const support = navigationFor(['dashboard:read', 'user:read']);
    expect(support.filter((e) => e.state === 'enabled').map((e) => e.key)).toEqual([
      'dashboard',
      'users',
    ]);
    expect(support.filter((e) => e.state === 'disabled').map((e) => e.key)).toEqual([
      'listings',
      'orders',
      'reports',
    ]);

    const superAdmin = navigationFor([
      'dashboard:read',
      'user:read',
      'audit:read',
      'admin-user:manage',
      'catalog:manage',
    ]);
    expect(superAdmin.filter((e) => e.state === 'enabled').map((e) => e.key)).toEqual([
      'dashboard',
      'users',
      'admins',
      'audit',
      'catalog',
    ]);
    // Sans catalog:manage (MODERATOR, SUPPORT), l'entrée Référentiels est masquée.
    expect(support.some((e) => e.key === 'catalog')).toBe(false);
  });
});

describe('form schemas', () => {
  it('normalizes Togolese phone numbers', () => {
    expect(loginSchema.parse({ phone: '90 12 34 56', password: 'x' }).phone).toBe('+22890123456');
    expect(loginSchema.safeParse({ phone: '12', password: 'x' }).success).toBe(false);
  });

  it('checks the new password and its confirmation', () => {
    expect(
      newPasswordSchema.safeParse({ newPassword: 'court', confirmation: 'court' }).success,
    ).toBe(false);
    const mismatch = newPasswordSchema.safeParse({
      newPassword: 'longue-phrase',
      confirmation: 'autre-phrase',
    });
    expect(mismatch.success).toBe(false);
    expect(mismatch.error?.issues[0]?.message).toBe('passwordMismatch');
  });

  it('accepts TOTP and backup codes only', () => {
    expect(mfaCodeSchema.safeParse({ code: '123456' }).success).toBe(true);
    expect(mfaCodeSchema.safeParse({ code: 'ABCDE-FGHJK' }).success).toBe(true);
    expect(mfaCodeSchema.safeParse({ code: '12345' }).success).toBe(false);
  });

  it('requires a reason and an internal role', () => {
    expect(reasonSchema.safeParse({ reason: '  ok ' }).success).toBe(false);
    expect(
      createAdminSchema.safeParse({ phone: '90123456', displayName: 'Afi', role: 'PRODUCER' })
        .success,
    ).toBe(false);
    expect(
      createAdminSchema.safeParse({ phone: '90123456', displayName: 'Afi', role: 'SUPPORT' })
        .success,
    ).toBe(true);
  });
});
