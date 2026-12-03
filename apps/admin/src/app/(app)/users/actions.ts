'use server';

import { adminApi } from '@/lib/admin-session';
import { mutate, uuidSchema } from '@/lib/mutation';
import { reasonSchema, type ActionResult } from '@/lib/schemas';
import { USER_ROLES, oneOf } from '@/lib/format';

const invalid = { ok: false, code: 'VALIDATION_FAILED' } as const;

export async function changeUserStatusAction(
  userId: string,
  target: 'suspension' | 'reactivation',
  input: { reason: string },
): Promise<ActionResult<unknown>> {
  const id = uuidSchema.safeParse(userId);
  const body = reasonSchema.safeParse(input);
  if (!id.success || !body.success || (target !== 'suspension' && target !== 'reactivation'))
    return invalid;
  const api = await adminApi();
  return mutate(
    () =>
      target === 'suspension'
        ? api.POST('/api/v1/admin/users/{userId}/suspension', {
            params: { path: { userId: id.data } },
            body: body.data,
          })
        : api.POST('/api/v1/admin/users/{userId}/reactivation', {
            params: { path: { userId: id.data } },
            body: body.data,
          }),
    `/users/${id.data}`,
  );
}

export async function changeUserRoleAction(
  userId: string,
  role: string,
  operation: 'grant' | 'revoke',
): Promise<ActionResult<unknown>> {
  const id = uuidSchema.safeParse(userId);
  const validRole = oneOf(role, USER_ROLES);
  if (!id.success || !validRole) return invalid;
  const api = await adminApi();
  const params = { params: { path: { userId: id.data, role: validRole } } };
  return mutate(
    () =>
      operation === 'grant'
        ? api.PUT('/api/v1/admin/users/{userId}/roles/{role}', params)
        : api.DELETE('/api/v1/admin/users/{userId}/roles/{role}', params),
    `/users/${id.data}`,
  );
}
