import { PERMISSIONS as P } from '@/config/permissions';
import { packageById } from '@/mocks/company';
import { db } from '@/mocks/db';
import { authorize } from '@/services/authz';
import { ApiError, mockRequest } from '@/services/mock';
import { getMember, topupBalance } from '@/services/memberService';

// Package → Buy Now / Activation: a member pays a joining package from their top-up wallet to activate
// their own free ID or one in their downline.
const inDownline = (memberId, targetId) => db.subtreeIds(memberId).includes(targetId);

const activationService = {
  // Free IDs the member may activate: their own and everyone below them
  getActivatable: (memberId) =>
    mockRequest(() => {
      authorize(P.ID_ACTIVATE, { memberId });
      return db
        .subtreeIds(memberId)
        .map((id) => db.members.get(id))
        .filter((m) => m.status !== 'active')
        .map((m) => ({
          id: m.id,
          name: m.name,
          mobile: m.mobile,
          sponsorId: m.sponsorId,
          position: m.position,
          joinedAt: m.joinedAt,
          status: m.status,
        }));
    }),

  // Activations paid from this member's top-up wallet
  getMyActivations: (memberId) =>
    mockRequest(() => {
      authorize(P.ID_ACTIVATE, { memberId });
      return db.activations.filter((a) => a.paidBy === memberId);
    }),

  activate: (memberId, { targetId, packageId }) =>
    mockRequest(() => {
      authorize(P.ID_ACTIVATE, { memberId });
      const target = getMember(targetId.trim().toUpperCase());
      if (!inDownline(memberId, target.id)) {
        throw new ApiError('You can activate your own ID or an ID in your downline only', 403);
      }
      if (target.status === 'active') throw new ApiError(`${target.id} is already active`, 409);
      const pkg = packageById(packageId);
      if (!pkg) throw new ApiError('Select a package', 422);
      if (pkg.amount > topupBalance(memberId)) {
        throw new ApiError('Insufficient top-up wallet balance', 422);
      }
      const activation = db.activateId(target, pkg, { mode: 'Top-up wallet', paidBy: memberId });
      db.rebuildLedger();
      return activation;
    }),
};

export default activationService;
