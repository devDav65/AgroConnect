import { describe, expect, it } from 'vitest';
import {
  changePasswordSchema,
  loginSchema,
  newPasswordSchema,
  otpSchema,
  profileSchema,
  registerInfoSchema,
  registerRequestSchema,
  rolesSchema,
} from './schemas';

/** Clés d'erreur par champ, pour comparer facilement. */
function issues(result: {
  success: boolean;
  error?: { issues: { path: PropertyKey[]; message: string }[] };
}) {
  return Object.fromEntries((result.error?.issues ?? []).map((i) => [i.path.join('.'), i.message]));
}

const validInfo = {
  displayName: ' Kossi Mensah ',
  phone: '90 12 34 56',
  password: 'igname-de-kara',
  confirmation: 'igname-de-kara',
  acceptTerms: true,
};

describe('loginSchema', () => {
  it('normalizes the phone number', () => {
    expect(loginSchema.parse({ phone: '90 12 34 56', password: 'x' })).toEqual({
      phone: '+22890123456',
      password: 'x',
    });
  });

  it('rejects an invalid phone and an empty password', () => {
    expect(issues(loginSchema.safeParse({ phone: '1234', password: '' }))).toEqual({
      phone: 'phoneInvalid',
      password: 'required',
    });
    expect(issues(loginSchema.safeParse({ phone: '', password: 'x' }))).toEqual({
      phone: 'required',
    });
  });
});

describe('registerInfoSchema', () => {
  it('accepts valid input and trims the name', () => {
    const parsed = registerInfoSchema.parse(validInfo);
    expect(parsed.displayName).toBe('Kossi Mensah');
    expect(parsed.phone).toBe('+22890123456');
  });

  it.each([
    [{ password: 'court', confirmation: 'court' }, 'password', 'passwordTooShort'],
    [{ password: 'x'.repeat(129), confirmation: 'x'.repeat(129) }, 'password', 'passwordTooLong'],
    [{ confirmation: 'autre-chose' }, 'confirmation', 'passwordMismatch'],
    [{ acceptTerms: false }, 'acceptTerms', 'termsRequired'],
    [{ displayName: '   ' }, 'displayName', 'required'],
    [{ displayName: 'a'.repeat(101) }, 'displayName', 'tooLong'],
    [{ phone: '+33612345678' }, 'phone', 'phoneInvalid'],
  ])('rejects %o', (override, field, key) => {
    expect(issues(registerInfoSchema.safeParse({ ...validInfo, ...override }))[field]).toBe(key);
  });
});

describe('rolesSchema', () => {
  it('requires at least one self-assignable role', () => {
    expect(rolesSchema.safeParse({ roles: ['PRODUCER', 'BUYER'] }).success).toBe(true);
    expect(issues(rolesSchema.safeParse({ roles: [] })).roles).toBe('rolesRequired');
    expect(rolesSchema.safeParse({ roles: ['ADMIN'] }).success).toBe(false);
    expect(rolesSchema.safeParse({ roles: ['EXPERT'] }).success).toBe(false);
  });
});

describe('otpSchema', () => {
  it.each(['123456', ' 000000 '])('accepts %s', (otp) => {
    expect(otpSchema.safeParse({ otp }).success).toBe(true);
  });
  it.each(['12345', '1234567', '12a456', ''])('rejects %s', (otp) => {
    expect(issues(otpSchema.safeParse({ otp })).otp).toBe('otpInvalid');
  });
});

describe('password schemas', () => {
  it('newPasswordSchema checks the confirmation', () => {
    expect(
      issues(newPasswordSchema.safeParse({ password: 'igname-de-kara', confirmation: 'x' })),
    ).toEqual({ confirmation: 'passwordMismatch' });
  });

  it('changePasswordSchema requires the current password', () => {
    expect(
      issues(
        changePasswordSchema.safeParse({
          currentPassword: '',
          password: 'igname-de-kara',
          confirmation: 'igname-de-kara',
        }),
      ),
    ).toEqual({ currentPassword: 'required' });
  });
});

describe('profileSchema', () => {
  it('trims and limits the display name', () => {
    expect(profileSchema.parse({ displayName: '  Ama ' })).toEqual({ displayName: 'Ama' });
  });
});

describe('registerRequestSchema', () => {
  it('requires the terms to be accepted and a valid OTP', () => {
    const base = {
      displayName: 'Ama',
      phone: '+22890123456',
      password: 'igname-de-kara',
      otp: '123456',
      roles: ['PRODUCER'],
      acceptTerms: true,
    };
    expect(registerRequestSchema.safeParse(base).success).toBe(true);
    expect(registerRequestSchema.safeParse({ ...base, acceptTerms: false }).success).toBe(false);
    expect(registerRequestSchema.safeParse({ ...base, otp: '12' }).success).toBe(false);
  });
});
