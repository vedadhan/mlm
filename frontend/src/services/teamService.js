import { db } from '@/mocks/db';
import { mockRequest } from '@/services/mock';
import { getMember } from '@/services/memberService';

const summary = (member) => ({
  id: member.id,
  name: member.name,
  mobile: member.mobile,
  city: member.city,
  state: member.state,
  position: member.position,
  sponsorId: member.sponsorId,
  sponsorName: db.members.get(member.sponsorId)?.name ?? '—',
  joinedAt: member.joinedAt,
  activatedAt: member.activatedAt,
  status: member.status,
  rankLevel: member.rankLevel,
  selfBv: member.selfBv,
  leftBv: member.leftBv ?? 0,
  rightBv: member.rightBv ?? 0,
  leftCount: member.leftCount ?? 0,
  rightCount: member.rightCount ?? 0,
});

function buildTree(id, depth) {
  if (!id || depth < 0) return null;
  const member = db.members.get(id);
  if (!member) return null;
  return {
    ...summary(member),
    left: buildTree(member.leftId, depth - 1),
    right: buildTree(member.rightId, depth - 1),
    hasMoreLeft: depth === 0 && Boolean(member.leftId),
    hasMoreRight: depth === 0 && Boolean(member.rightId),
  };
}

// Members below `rootId` with their level relative to it
function downline(rootId, side) {
  const root = getMember(rootId);
  const starts =
    side === 'left' ? [root.leftId] : side === 'right' ? [root.rightId] : [root.leftId, root.rightId];
  const result = [];
  const walk = (id, level, leg) => {
    if (!id) return;
    const member = db.members.get(id);
    result.push({ ...summary(member), level, leg });
    walk(member.leftId, level + 1, leg);
    walk(member.rightId, level + 1, leg);
  };
  starts.forEach((id) => walk(id, 1, id === root.leftId ? 'left' : 'right'));
  return result;
}

const teamService = {
  // Binary tree rooted at `rootId`, `depth` levels deep (the UI lets members drill down further)
  getTree: (rootId, depth = 3) => mockRequest(() => buildTree(rootId, depth)),

  getDownline: (memberId, side = 'all') => mockRequest(() => downline(memberId, side)),

  getDirect: (memberId) =>
    mockRequest(() =>
      [...db.members.values()].filter((m) => m.sponsorId === memberId).map((m) => summary(m)),
    ),

  getLevelWise: (memberId) =>
    mockRequest(() => {
      const all = downline(memberId, 'all');
      const levels = new Map();
      all.forEach((m) => {
        const entry = levels.get(m.level) ?? {
          level: m.level,
          total: 0,
          active: 0,
          inactive: 0,
          members: [],
        };
        entry.total += 1;
        entry[m.status === 'active' ? 'active' : 'inactive'] += 1;
        entry.members.push(m);
        levels.set(m.level, entry);
      });
      return [...levels.values()].sort((a, b) => a.level - b.level);
    }),

  // Used by wallet transfer to confirm the receiver before sending money
  lookupMember: (memberId) => mockRequest(() => summary(getMember(memberId.trim().toUpperCase()))),
};

export default teamService;
