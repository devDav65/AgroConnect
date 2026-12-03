'use server';

import { adminApi } from '@/lib/admin-session';
import { mutate, uuidSchema } from '@/lib/mutation';
import { INTERNAL_ROLES, createAdminSchema, reasonSchema, type ActionResult } from '@/lib/schemas';
import { oneOf } from '@/lib/format';

const invalid = { ok: false, code: 'VALIDATION_FAILED' } as const;

export type CreatedAdmin = { id: string; displayName: string; temporaryPassword: string };

export async function createAdminAction(input: {
  phone: string;
  displayName: string;
  role: string;
}): Promise<ActionResult<CreatedAdmin>> {
  const body = createAdminSchema.safeParse(input);
  if (!body.success) return invalid;
  const api = await adminApi();
  const result = await mutate(
    () => api.POST('/api/v1/admin/admins', { body: body.data }),
    '/admins',
  );
  if (!result.ok) return result;
  return {
    ok: true,
    data: {
      id: result.data?.admin?.id ?? '',
      displayName: result.data?.admin?.displayName ?? '',
      temporaryPassword: result.data?.temporaryPassword ?? '',
    },
  };
}

export async function changeAdminStatusAction(
  adminId: string,
  target: 'deactivation' | 'reactivation',
  input: { reason: string },
): Promise<ActionResult<unknown>> {
  const id = uuidSchema.safeParse(adminId);
  const body = reasonSchema.safeParse(input);
  if (!id.success || !body.success) return invalid;
  const api = await adminApi();
  const params = { params: { path: { adminId: id.data } }, body: body.data };
  return mutate(
    () =>
      target === 'deactivation'
        ? api.POST('/api/v1/admin/admins/{adminId}/deactivation', params)
        : api.POST('/api/v1/admin/admins/{adminId}/reactivation', params),
    `/admins/${id.data}`,
  );
}

export async function changeAdminRoleAction(
  adminId: string,
  role: string,
): Promise<ActionResult<unknown>> {
  const id = uuidSchema.safeParse(adminId);
  const validRole = oneOf(role, INTERNAL_ROLES);
  if (!id.success || !validRole) return invalid;
  const api = await adminApi();
  return mutate(
    () =>
      api.PUT('/api/v1/admin/admins/{adminId}/role', {
        params: { path: { adminId: id.data } },
        body: { role: validRole },
      }),
    `/admins/${id.data}`,
  );
}

export async function resetAdminMfaAction(adminId: string): Promise<ActionResult<unknown>> {
  const id = uuidSchema.safeParse(adminId);
  if (!id.success) return invalid;
  const api = await adminApi();
  return mutate(
    () =>
      api.POST('/api/v1/admin/admins/{adminId}/mfa-reset', {
        params: { path: { adminId: id.data } },
      }),
    `/admins/${id.data}`,
  );
}
