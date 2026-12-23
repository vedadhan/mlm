import { ROLES } from '@/config/constants';
import { DEMO_ADMIN, DEMO_MEMBER_ID, DEMO_MEMBER_PASSWORD, db } from '@/mocks/db';
import { ApiError, mockRequest } from '@/services/mock';

const toSession = (member) => ({
  role: ROLES.MEMBER,
  token: `mock-token-${member.id}`,
  user: { id: member.id, name: member.name, email: member.email },
});

// Binary placement: walk down the chosen leg from the sponsor to the first free slot (extreme left/right),
// then bump the left/right counts of every upline member.
function placeInTree(member, sponsorId, side) {
  let parent = db.members.get(sponsorId);
  while (parent[`${side}Id`]) parent = db.members.get(parent[`${side}Id`]);
  parent[`${side}Id`] = member.id;
  Object.assign(member, { parentId: parent.id, position: side, leftId: null, rightId: null });

  let child = member;
  let upline = parent;
  while (upline) {
    const key = upline.leftId === child.id ? 'leftCount' : 'rightCount';
    upline[key] = (upline[key] ?? 0) + 1;
    child = upline;
    upline = db.members.get(upline.parentId);
  }
}

// Newly registered members get a password of their own; the demo member uses DEMO_MEMBER_PASSWORD
const passwords = new Map([[DEMO_MEMBER_ID, DEMO_MEMBER_PASSWORD]]);

const authService = {
  login: ({ userId, password }) =>
    mockRequest(() => {
      const id = userId.trim().toUpperCase();
      const member =
        db.members.get(id) ?? [...db.members.values()].find((m) => m.email === userId.trim().toLowerCase());
      if (!member || passwords.get(member.id) !== password) {
        throw new ApiError('Invalid Member ID or password', 401);
      }
      return toSession(member);
    }),

  adminLogin: ({ username, password }) =>
    mockRequest(() => {
      if (username.trim() !== DEMO_ADMIN.username || password !== DEMO_ADMIN.password) {
        throw new ApiError('Invalid admin credentials', 401);
      }
      return {
        role: ROLES.ADMIN,
        token: 'mock-admin-token',
        user: { id: 'ADMIN', name: DEMO_ADMIN.name, email: 'admin@ayuvexa.com' },
      };
    }),

  register: (form) =>
    mockRequest(() => {
      const sponsorId = form.sponsorId.trim().toUpperCase();
      if (sponsorId && !db.members.has(sponsorId)) {
        throw new ApiError(`Sponsor ID ${sponsorId} was not found`, 422);
      }
      const id = db.nextId();
      const member = {
        id,
        name: form.name.trim(),
        email: form.email.trim().toLowerCase(),
        mobile: form.mobile,
        dob: form.dob,
        gender: form.gender,
        city: form.city,
        state: form.state,
        pincode: form.pincode,
        address: '',
        sponsorId: sponsorId || 'AYU100001',
        sponsorName: db.members.get(sponsorId)?.name ?? 'Ayuvexa Lifecare',
        position: form.position,
        joinedAt: new Date().toISOString(),
        status: 'inactive',
        rankLevel: 0,
        selfBv: 0,
        leftBv: 0,
        rightBv: 0,
        leftCount: 0,
        rightCount: 0,
        level: 0,
        kyc: {
          aadhaar: { status: 'not_uploaded' },
          pan: { status: 'not_uploaded' },
          bank: { status: 'not_uploaded' },
        },
        bank: {},
        nominee: {},
      };
      db.members.set(id, member);
      if (db.members.has(sponsorId)) placeInTree(member, sponsorId, form.position);
      db.allMembers.unshift({ ...member, kycStatus: 'not_uploaded' });
      passwords.set(id, form.password);
      return { ...toSession(member), memberId: id };
    }),

  forgotPassword: ({ userId }) =>
    mockRequest(() => {
      if (!userId.trim()) throw new ApiError('Please enter your Member ID or email', 422);
      return {
        message: 'If the account exists, password reset instructions have been sent to the registered email.',
      };
    }),

  changePassword: ({ memberId, currentPassword, newPassword }) =>
    mockRequest(() => {
      if (passwords.get(memberId) !== currentPassword)
        throw new ApiError('Current password is incorrect', 422);
      passwords.set(memberId, newPassword);
      return { message: 'Password updated successfully' };
    }),
};

export default authService;
