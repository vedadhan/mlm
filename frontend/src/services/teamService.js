import { get, path } from '@/services/api/request';

const teamService = {
  // Binary tree rooted at `rootId`, `depth` levels deep (the UI lets members drill down further)
  getTree: (rootId, depth = 3) => get(path`/team/tree/${rootId}`, { depth }),
  getDownline: (memberId, side = 'all') => get(path`/members/${memberId}/downline`, { side }),
  getDirect: (memberId) => get(path`/members/${memberId}/direct`),
  getLevelWise: (memberId) => get(path`/members/${memberId}/levels`),
  // Public: confirms a sponsor (join form) or transfer receiver by name. Returns nothing personal.
  lookupMember: (memberId) => get(path`/members/${memberId}/lookup`),
};

export default teamService;
