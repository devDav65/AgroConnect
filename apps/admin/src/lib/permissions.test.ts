import { describe, expect, it } from 'vitest';
import { REPORT_STATUSES, reportActionsFor, storageOrigin } from './moderation';
import { navigationFor } from './permissions';
import { statusFilter } from './queue';
import {
  conclusionSchema,
  createAdminSchema,
  dismissalNoteSchema,
  loginSchema,
  mfaCodeSchema,
  moderationReasonSchema,
  newPasswordSchema,
  reasonSchema,
} from './schemas';

/** Permissions de chaque rôle interne (migrations V3, V18 à V20 ; BackOfficePersistenceIntegrationTest). */
const ROLE_PERMISSIONS = {
  SUPER_ADMIN: [
    'dashboard:read',
    'user:read',
    'user:suspend',
    'user:manage-roles',
    'audit:read',
    'admin-user:manage',
    'catalog:manage',
    'verification:review',
    'report:review',
    'dispute:manage',
  ],
  ADMIN: [
    'dashboard:read',
    'user:read',
    'user:suspend',
    'user:manage-roles',
    'audit:read',
    'catalog:manage',
    'verification:review',
    'report:review',
    'dispute:manage',
  ],
  MODERATOR: [
    'dashboard:read',
    'user:read',
    'user:suspend',
    'verification:review',
    'report:review',
  ],
  SUPPORT: ['dashboard:read', 'user:read', 'dispute:manage'],
} as const;

const enabled = (permissions: readonly string[]) =>
  navigationFor(permissions)
    .filter((e) => e.state === 'enabled')
    .map((e) => e.key);

describe('navigation', () => {
  it('shows each internal role only the sections it is allowed to use', () => {
    expect(enabled(ROLE_PERMISSIONS.SUPER_ADMIN)).toEqual([
      'dashboard',
      'users',
      'verifications',
      'reports',
      'disputes',
      'admins',
      'audit',
      'catalog',
    ]);
    expect(enabled(ROLE_PERMISSIONS.ADMIN)).toEqual([
      'dashboard',
      'users',
      'verifications',
      'reports',
      'disputes',
      'audit',
      'catalog',
    ]);
    // MODERATOR : pas de litiges ; SUPPORT : ni vérifications ni signalements.
    expect(enabled(ROLE_PERMISSIONS.MODERATOR)).toEqual([
      'dashboard',
      'users',
      'verifications',
      'reports',
    ]);
    expect(enabled(ROLE_PERMISSIONS.SUPPORT)).toEqual(['dashboard', 'users', 'disputes']);
  });

  it('keeps future sections visible but disabled', () => {
    expect(
      navigationFor(ROLE_PERMISSIONS.SUPPORT)
        .filter((e) => e.state === 'disabled')
        .map((e) => e.key),
    ).toEqual(['listings', 'orders']);
    expect(navigationFor([]).filter((e) => e.state === 'enabled')).toEqual([]);
  });
});

describe('report actions', () => {
  const open = (targetType: string) => ({ status: 'OPEN', targetType });

  it('offers the measure that fits the reported content', () => {
    expect(reportActionsFor(open('LISTING'), ROLE_PERMISSIONS.MODERATOR)).toEqual([
      'dismissal',
      'listing-removal',
      'user-suspension',
    ]);
    expect(reportActionsFor(open('MESSAGE'), ROLE_PERMISSIONS.ADMIN)).toEqual([
      'dismissal',
      'message-hiding',
      'user-suspension',
    ]);
    expect(reportActionsFor(open('USER'), ROLE_PERMISSIONS.SUPER_ADMIN)).toEqual([
      'dismissal',
      'user-suspension',
    ]);
  });

  it('offers nothing without report:review, and no suspension without user:suspend', () => {
    expect(reportActionsFor(open('LISTING'), ROLE_PERMISSIONS.SUPPORT)).toEqual([]);
    expect(reportActionsFor(open('LISTING'), ['report:review'])).toEqual([
      'dismissal',
      'listing-removal',
    ]);
  });

  it('offers nothing once the report is closed', () => {
    expect(
      reportActionsFor({ status: 'ACTIONED', targetType: 'LISTING' }, ROLE_PERMISSIONS.ADMIN),
    ).toEqual([]);
  });
});

describe('moderation helpers', () => {
  it('defaults each queue to the items to handle', () => {
    expect(statusFilter(undefined, REPORT_STATUSES, 'OPEN')).toBe('OPEN');
    expect(statusFilter('ALL', REPORT_STATUSES, 'OPEN')).toBe('ALL');
    expect(statusFilter('DISMISSED', REPORT_STATUSES, 'OPEN')).toBe('DISMISSED');
    expect(statusFilter("'; DROP", REPORT_STATUSES, 'OPEN')).toBe('OPEN');
  });

  it('allows only the storage origin in the CSP', () => {
    expect(storageOrigin({ S3_ENDPOINT: 'http://localhost:8333' })).toBe('http://localhost:8333');
    expect(
      storageOrigin({
        S3_PUBLIC_ENDPOINT: 'https://files.example.test/bucket',
        S3_ENDPOINT: 'http://localhost:8333',
      }),
    ).toBe('https://files.example.test');
    expect(storageOrigin({ S3_PUBLIC_ENDPOINT: ' ', S3_ENDPOINT: 'http://s3:8333' })).toBe(
      'http://s3:8333',
    );
    expect(storageOrigin({ S3_ENDPOINT: "javascript:alert('x')" })).toBeNull();
    expect(storageOrigin({ S3_ENDPOINT: 'not a url; script-src *' })).toBeNull();
    expect(storageOrigin({})).toBeNull();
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

  it('requires a moderation reason (3 to 300) and a dispute conclusion (3 to 1000)', () => {
    expect(moderationReasonSchema.safeParse({ reason: ' ok ' }).success).toBe(false);
    expect(moderationReasonSchema.safeParse({ reason: 'x'.repeat(301) }).success).toBe(false);
    expect(moderationReasonSchema.parse({ reason: '  Arnaque  ' }).reason).toBe('Arnaque');
    expect(conclusionSchema.safeParse({ reason: '' }).error?.issues[0]?.message).toBe(
      'conclusionTooShort',
    );
    expect(conclusionSchema.safeParse({ reason: 'x'.repeat(1000) }).success).toBe(true);
    expect(conclusionSchema.safeParse({ reason: 'x'.repeat(1001) }).success).toBe(false);
    // Classement sans suite : la note est facultative.
    expect(dismissalNoteSchema.safeParse({ reason: '' }).success).toBe(true);
    expect(dismissalNoteSchema.safeParse({ reason: 'x'.repeat(501) }).success).toBe(false);
  });
});
