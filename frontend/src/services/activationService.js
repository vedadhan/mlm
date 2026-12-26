import { get, path, postOnce } from '@/services/api/request';

// Package → Buy Now / Activation: a member pays a joining package from their top-up wallet to activate
// their own free ID or one in their downline.
const activationService = {
  getActivatable: (memberId) => get(path`/members/${memberId}/activatable`),
  // Activations paid from this member's top-up wallet
  getMyActivations: (memberId) => get(path`/members/${memberId}/activations`),
  activate: (memberId, { targetId, packageId }) =>
    postOnce(path`/members/${memberId}/activations`, { targetId, packageId }),
};

export default activationService;
