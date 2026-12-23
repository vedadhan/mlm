import { ROLES, STORAGE_KEYS } from '@/config/constants';
import { can, NO_RESTRICTIONS, PERMISSIONS } from '@/config/permissions';
import { db } from '@/mocks/db';
import { ApiError } from '@/services/mock';
import storage from '@/utils/storage';

// Mock of the backend's authorization middleware. Every protected service call starts with authorize(),
// which resolves the caller from the bearer token (the same one the axios client sends) and checks the
// shared permission table — so hiding a menu item is never the only thing stopping a member.
// A real backend verifies a signed JWT; these mock tokens just encode the role and ID.
export const ADMIN_TOKEN = 'mock.admin';
const MEMBER_TOKEN_PREFIX = 'mock.member.';
export const memberToken = (id) => `${MEMBER_TOKEN_PREFIX}${id}`;

export const LOGIN_BLOCKED_MESSAGE =
  'Your login has been blocked by the administrator. Please contact support.';

// Actions still allowed while an admin-issued temporary password is waiting to be changed
const ALLOWED_WITH_TEMPORARY_PASSWORD = new Set([PERMISSIONS.PASSWORD_CHANGE, PERMISSIONS.PROFILE_VIEW]);

export function currentPrincipal() {
  const token = storage.get(STORAGE_KEYS.AUTH_TOKEN);
  if (token === ADMIN_TOKEN) return { role: ROLES.ADMIN, id: 'ADMIN', restrictions: NO_RESTRICTIONS };

  const id =
    typeof token === 'string' &&
    token.startsWith(MEMBER_TOKEN_PREFIX) &&
    token.slice(MEMBER_TOKEN_PREFIX.length);
  const member = id && db.members.get(id);
  const login = id && db.credentials.get(id);
  if (!member || !login) throw new ApiError('Your session has expired. Please sign in again.', 401);
  if (member.restrictions?.login) throw new ApiError(LOGIN_BLOCKED_MESSAGE, 401);
  return {
    role: ROLES.MEMBER,
    id,
    restrictions: member.restrictions ?? NO_RESTRICTIONS,
    mustChangePassword: Boolean(login.mustChangePassword),
  };
}

// Throws 401/403 unless the caller holds `permission`. Pass `memberId` for member-owned data:
// members may only touch their own records (admins act on anyone).
export function authorize(permission, { memberId } = {}) {
  const principal = currentPrincipal();
  if (!can(principal, permission)) {
    throw new ApiError('You do not have permission to perform this action', 403);
  }
  if (principal.role === ROLES.MEMBER) {
    if (principal.mustChangePassword && !ALLOWED_WITH_TEMPORARY_PASSWORD.has(permission)) {
      throw new ApiError('Change your temporary password to continue', 403);
    }
    if (memberId !== undefined && memberId !== principal.id) {
      throw new ApiError('You can only access your own account', 403);
    }
  }
  return principal;
}
