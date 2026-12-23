import { ROLES } from '@/config/constants';
import { PERMISSIONS } from '@/config/permissions';
import { COMPANY_ID, COMPANY_NAME, DEMO_ADMIN, db } from '@/mocks/db';
import {
  ADMIN_TOKEN,
  authorize,
  currentPrincipal,
  LOGIN_BLOCKED_MESSAGE,
  memberToken,
} from '@/services/authz';
import { ApiError, mockRequest } from '@/services/mock';
import { generatePassword, passwordError } from '@/utils/password';

const ADMIN_SESSION = {
  role: ROLES.ADMIN,
  token: ADMIN_TOKEN,
  user: { id: 'ADMIN', name: DEMO_ADMIN.name, email: 'admin@ayuvexa.com' },
};

const toSession = (member) => ({
  role: ROLES.MEMBER,
  token: memberToken(member.id),
  user: { id: member.id, name: member.name, email: member.email },
  restrictions: { ...member.restrictions },
  mustChangePassword: Boolean(db.credentials.get(member.id)?.mustChangePassword),
});

const findMember = (userId) => {
  const value = userId.trim();
  return (
    db.members.get(value.toUpperCase()) ??
    db.allMembers.find((m) => m.email && m.email === value.toLowerCase())
  );
};

// Sets (or replaces) a member's login. Returns the plain password once so the admin can hand it over;
// it is never readable again afterwards.
export function issueCredentials(memberId, { password, mustChangePassword = true } = {}) {
  const value = password || generatePassword();
  const invalid = passwordError(value);
  if (invalid) throw new ApiError(invalid, 422);
  db.credentials.set(memberId, { password: value, mustChangePassword, issuedAt: new Date().toISOString() });
  return { memberId, password: value, mustChangePassword };
}

const authService = {
  login: ({ userId, password }) =>
    mockRequest(() => {
      const member = findMember(userId);
      const login = member && db.credentials.get(member.id);
      if (!login || login.password !== password) {
        throw new ApiError('Invalid Member ID or password', 401);
      }
      if (member.restrictions?.login) throw new ApiError(LOGIN_BLOCKED_MESSAGE, 403);
      return toSession(member);
    }),

  adminLogin: ({ username, password }) =>
    mockRequest(() => {
      // Username is case-insensitive (ADMIN / admin); the password is not
      const sameUser = username.trim().toUpperCase() === DEMO_ADMIN.username.toUpperCase();
      if (!sameUser || password !== DEMO_ADMIN.password) {
        throw new ApiError('Invalid admin credentials', 401);
      }
      return ADMIN_SESSION;
    }),

  // Re-reads the signed-in user, so restrictions or a password reset by the admin apply without a re-login
  getSession: () =>
    mockRequest(() => {
      const principal = currentPrincipal();
      return principal.role === ROLES.ADMIN ? ADMIN_SESSION : toSession(db.members.get(principal.id));
    }),

  // Public sign-up. Creates no login: the admin reviews the request and issues the Member ID and password.
  submitJoinRequest: (form) =>
    mockRequest(() => {
      const sponsorId = form.sponsorId.trim().toUpperCase();
      if (sponsorId && !db.members.has(sponsorId)) {
        throw new ApiError(`Sponsor ID ${sponsorId} was not found`, 422);
      }
      const email = form.email.trim().toLowerCase();
      const taken = [...db.allMembers, ...db.joinRequests.filter((r) => r.status === 'pending')].some(
        (m) => m.email === email || m.mobile === form.mobile,
      );
      if (taken) {
        throw new ApiError('This email or mobile number is already registered or awaiting approval', 422);
      }
      const request = {
        id: `JR${5001 + db.joinRequests.length}`,
        name: form.name.trim(),
        email,
        mobile: form.mobile,
        dob: form.dob,
        gender: form.gender,
        city: form.city.trim(),
        state: form.state,
        pincode: form.pincode,
        sponsorId: sponsorId || COMPANY_ID,
        sponsorName: db.members.get(sponsorId)?.name ?? COMPANY_NAME,
        position: form.position,
        requestedAt: new Date().toISOString(),
        status: 'pending',
        memberId: null,
        remark: null,
      };
      db.joinRequests.unshift(request);
      return request;
    }),

  // Passwords are managed by the admin, so a reset request becomes a support ticket in the admin panel
  forgotPassword: ({ userId }) =>
    mockRequest(() => {
      if (!userId.trim()) throw new ApiError('Please enter your Member ID or email', 422);
      const member = findMember(userId);
      if (member && db.credentials.has(member.id)) {
        const ticket = {
          id: `TKT${1200 + db.admin.tickets.length}`,
          memberId: member.id,
          memberName: member.name,
          kind: 'complaint',
          subject: 'Password reset request',
          message: 'Requested from the Forgot Password page. Please issue a new password.',
          createdAt: new Date().toISOString(),
          status: 'open',
          reply: null,
        };
        db.tickets.push(ticket);
        db.admin.tickets.push(ticket);
      }
      return {
        message:
          'If the account exists, your request has been sent to the administrator, who will share a new password on your registered mobile or email.',
      };
    }),

  changePassword: ({ memberId, currentPassword, newPassword }) =>
    mockRequest(() => {
      authorize(PERMISSIONS.PASSWORD_CHANGE, { memberId });
      const login = db.credentials.get(memberId);
      if (login?.password !== currentPassword) throw new ApiError('Current password is incorrect', 422);
      const invalid = passwordError(newPassword);
      if (invalid) throw new ApiError(invalid, 422);
      issueCredentials(memberId, { password: newPassword, mustChangePassword: false });
      return { message: 'Password updated successfully' };
    }),
};

export default authService;
