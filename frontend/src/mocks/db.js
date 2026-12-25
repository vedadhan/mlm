// In-memory mock database. Everything is generated from a fixed seed so the numbers stay consistent
// across pages (team counts, BV totals, wallet balance). Mutations made through services are saved to
// localStorage, so members and credentials created by the admin survive a reload. Clear the
// `mlm.mockDb` key to reset. Replace the services with real API calls when the backend is ready.
import { STORAGE_KEYS } from '@/config/constants';
import { NO_RESTRICTIONS } from '@/config/permissions';
import storage from '@/utils/storage';

import {
  ACTIVATION_PACKAGES,
  ADMIN_CHARGE_RATE,
  INCENTIVE_TYPES,
  MATCHING_INCOME_PER_BV,
  rankByLevel,
  TDS_RATE,
} from './company';
import { PRODUCTS } from './products';

// ---------- deterministic helpers ----------
function mulberry32(seed) {
  let a = seed;
  return () => {
    a |= 0;
    a = (a + 0x6d2b79f5) | 0;
    let t = Math.imul(a ^ (a >>> 15), 1 | a);
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}

const rand = mulberry32(20261222);
const between = (min, max) => Math.floor(rand() * (max - min + 1)) + min;
const pick = (list) => list[Math.floor(rand() * list.length)];
const chance = (p) => rand() < p;

const DAY = 24 * 60 * 60 * 1000;
const today = new Date();
today.setHours(10, 30, 0, 0);
const daysAgo = (days) => new Date(today.getTime() - days * DAY).toISOString();

const FIRST_NAMES = [
  'Rahul',
  'Priya',
  'Amit',
  'Neha',
  'Sanjay',
  'Pooja',
  'Vikas',
  'Anjali',
  'Rohit',
  'Kavita',
  'Deepak',
  'Sunita',
  'Manish',
  'Ritu',
  'Ajay',
  'Meena',
  'Suresh',
  'Komal',
  'Nitin',
  'Swati',
  'Arvind',
  'Preeti',
  'Gaurav',
  'Shalini',
  'Rakesh',
  'Divya',
  'Alok',
  'Nisha',
  'Harish',
  'Sapna',
  'Mohit',
  'Aarti',
  'Sachin',
  'Rekha',
  'Pankaj',
  'Jyoti',
];
const LAST_NAMES = [
  'Kumar',
  'Singh',
  'Verma',
  'Sharma',
  'Das',
  'Yadav',
  'Gupta',
  'Mishra',
  'Pandey',
  'Tiwari',
  'Chauhan',
  'Srivastava',
  'Patel',
  'Jaiswal',
  'Maurya',
  'Agarwal',
  'Rai',
  'Tripathi',
  'Dubey',
  'Saxena',
];
const PLACES = [
  ['Lucknow', 'Uttar Pradesh'],
  ['Gorakhpur', 'Uttar Pradesh'],
  ['Varanasi', 'Uttar Pradesh'],
  ['Patna', 'Bihar'],
  ['Kolkata', 'West Bengal'],
  ['Siliguri', 'West Bengal'],
  ['Ranchi', 'Jharkhand'],
  ['Bhopal', 'Madhya Pradesh'],
  ['Jaipur', 'Rajasthan'],
  ['Delhi', 'Delhi'],
  ['Dehradun', 'Uttarakhand'],
  ['Guwahati', 'Assam'],
];

let idSeq = 100245;
const nextId = () => `AYU${++idSeq}`;

const randomPerson = () => {
  const first = pick(FIRST_NAMES);
  const last = pick(LAST_NAMES);
  const [city, state] = pick(PLACES);
  return {
    name: `${first} ${last}`,
    email: `${first}.${last}${between(1, 99)}@example.com`.toLowerCase(),
    mobile: `9${between(100000000, 999999999)}`,
    city,
    state,
  };
};

// ---------- the logged-in demo member ----------
export const DEMO_MEMBER_ID = 'AYU100245';
export const DEMO_MEMBER_PASSWORD = 'demo@123';
export const DEMO_ADMIN = Object.freeze({ username: 'ADMIN', password: '12345', name: 'Administrator' });
export const COMPANY_ID = 'AYU100001';
export const COMPANY_NAME = 'Ayuvexa Lifecare';

const me = {
  id: DEMO_MEMBER_ID,
  restrictions: { ...NO_RESTRICTIONS },
  name: 'Arjun Mehta',
  email: 'arjun.mehta@example.com',
  mobile: '9876500245',
  dob: '1992-08-17',
  gender: 'Male',
  address: '24, Civil Lines',
  city: 'Lucknow',
  state: 'Uttar Pradesh',
  pincode: '226001',
  sponsorId: 'AYU100001',
  sponsorName: 'Ayuvexa Lifecare',
  position: 'left',
  parentId: 'AYU100001',
  joinedAt: daysAgo(283),
  activatedAt: daysAgo(280),
  status: 'active',
  rankLevel: 1,
  selfBv: 2650,
  selfDp: 4100,
  level: 0,
  nominee: { name: 'Sneha Mehta', relation: 'Spouse' },
  bank: {
    accountName: 'Arjun Mehta',
    accountNumber: '50100234567812',
    ifsc: 'HDFC0001234',
    bankName: 'HDFC Bank',
    branch: 'Hazratganj, Lucknow',
  },
  pan: 'ABCPM1234K',
  kyc: {
    aadhaar: { status: 'approved', fileName: 'aadhaar-front.jpg', updatedAt: daysAgo(270) },
    pan: { status: 'pending', fileName: 'pan-card.pdf', updatedAt: daysAgo(3) },
    bank: { status: 'not_uploaded', fileName: null, updatedAt: null },
  },
};

// ---------- binary tree under the demo member ----------
const FILL_CHANCE = [1, 1, 0.92, 0.75, 0.55, 0.3];
const members = new Map([[me.id, { ...me, leftId: null, rightId: null }]]);

function growTree(parent, depth) {
  if (depth >= FILL_CHANCE.length) return;
  for (const position of ['left', 'right']) {
    if (!chance(FILL_CHANCE[depth])) continue;
    const ancestors = ancestorsOf(parent.id);
    const joinedDaysAgo = Math.max(2, 270 - depth * 45 - between(0, 40));
    const active = depth <= 2 ? chance(0.85) : chance(0.55);
    const node = {
      id: nextId(),
      ...randomPerson(),
      position,
      parentId: parent.id,
      // Directs are mostly sponsored by the demo member; deeper members are sponsored by someone above them
      sponsorId: depth <= 1 || chance(0.3) ? me.id : pick([parent.id, ...ancestors.slice(0, 2)]),
      joinedAt: daysAgo(joinedDaysAgo),
      activatedAt: active ? daysAgo(joinedDaysAgo - 1) : null,
      status: active ? 'active' : 'inactive',
      level: depth + 1,
      rankLevel: active && depth <= 2 && chance(0.4) ? 1 : 0,
      selfBv: active ? between(3, 18) * 50 : 0,
      leftId: null,
      rightId: null,
      kyc: { status: pick(['approved', 'approved', 'pending', 'not_uploaded']) },
      restrictions: { ...NO_RESTRICTIONS },
    };
    members.set(node.id, node);
    parent[`${position}Id`] = node.id;
    growTree(node, depth + 1);
  }
}

function ancestorsOf(id) {
  const result = [];
  let current = members.get(id);
  while (current && members.has(current.parentId)) {
    current = members.get(current.parentId);
    result.push(current.id);
  }
  return result;
}

growTree(members.get(me.id), 0);

// Group BV per subtree (each member's own purchases + everyone below)
function subtreeIds(rootId) {
  if (!rootId) return [];
  const node = members.get(rootId);
  return [rootId, ...subtreeIds(node.leftId), ...subtreeIds(node.rightId)];
}

const sumBv = (ids) => ids.reduce((total, id) => total + members.get(id).selfBv, 0);

for (const node of members.values()) {
  const left = subtreeIds(node.leftId);
  const right = subtreeIds(node.rightId);
  node.leftCount = left.length;
  node.rightCount = right.length;
  node.leftBv = sumBv(left);
  node.rightBv = sumBv(right);
}

// ---------- incomes ----------
const incomes = [];
let incomeSeq = 5000;

function addIncome(type, description, daysBack, gross, extra = {}) {
  const tds = Math.round(gross * TDS_RATE);
  const adminCharge = Math.round(gross * ADMIN_CHARGE_RATE);
  incomes.push({
    id: `INC${++incomeSeq}`,
    type,
    description,
    date: daysAgo(daysBack),
    gross,
    tds,
    adminCharge,
    net: gross - tds - adminCharge,
    memberId: me.id,
    status: daysBack <= 6 ? 'unpaid' : 'paid',
    ...extra,
  });
}

// Weekly matching bonus with carry forward
const matching = [];
let carryLeft = 0;
let carryRight = 0;
for (let week = 26; week >= 1; week--) {
  const newLeft = between(2, 14) * 50;
  const newRight = between(1, 13) * 50;
  const left = carryLeft + newLeft;
  const right = carryRight + newRight;
  const matched = Math.min(left, right);
  carryLeft = left - matched;
  carryRight = right - matched;
  const amount = Math.round(matched * MATCHING_INCOME_PER_BV);
  const row = {
    id: `WK${week}`,
    week: `Week ${27 - week}`,
    from: daysAgo(week * 7 + 6),
    to: daysAgo(week * 7),
    newLeft,
    newRight,
    leftBv: left,
    rightBv: right,
    matchedBv: matched,
    carryLeft,
    carryRight,
    amount,
  };
  matching.push(row);
  if (amount > 0) {
    addIncome('matching-bonus', `${row.week} matching (${matched} BV matched)`, week * 7 - 1, amount, {
      matchedBv: matched,
    });
  }
}

const retailCustomers = ['Walk-in customer', 'Neighbourhood order', 'Office colleague', 'Family referral'];
for (let i = 0; i < 9; i++) {
  const item = pick(PRODUCTS);
  const qty = between(1, 3);
  addIncome(
    'retail-profit',
    `${item.name} × ${qty} — ${pick(retailCustomers)}`,
    between(3, 240),
    (item.mrp - item.dp) * qty,
  );
}

addIncome('rank-award', 'AYU-Spark achieved — Coffee Mug (gift dispatched)', 205, 0, { gift: 'Coffee Mug' });
addIncome('growth-bonus', 'One time growth bonus — AYU-Spark', 205, 1000);
addIncome('monthly-growth', 'Monthly growth bonus — AYU-Spark maintained (Sep)', 92, 1000);
addIncome('monthly-growth', 'Monthly growth bonus — AYU-Spark maintained (Oct)', 61, 1000);
addIncome('monthly-growth', 'Monthly growth bonus — AYU-Spark maintained (Nov)', 30, 1000);
addIncome('bonanza', 'Diwali Bonanza — top performer reward', 55, 1500);

incomes.sort((a, b) => new Date(b.date) - new Date(a.date));

// ---------- orders ----------
const orders = [];
let orderSeq = 7100;
const ORDER_STATUSES = ['delivered', 'delivered', 'delivered', 'shipped', 'processing', 'cancelled'];
for (let i = 0; i < 9; i++) {
  const items = Array.from({ length: between(1, 3) }, () => {
    const item = pick(PRODUCTS);
    return {
      productId: item.id,
      name: item.name,
      qty: between(1, 3),
      dp: item.dp,
      mrp: item.mrp,
      bv: item.bv,
    };
  });
  const daysBack = between(4, 260);
  orders.push({
    id: `ORD${++orderSeq}`,
    memberId: me.id,
    memberName: me.name,
    date: daysAgo(daysBack),
    items,
    totalDp: items.reduce((t, it) => t + it.dp * it.qty, 0),
    totalBv: items.reduce((t, it) => t + it.bv * it.qty, 0),
    paymentMode: pick(['Wallet', 'UPI', 'Wallet']),
    status: daysBack < 6 ? pick(['processing', 'shipped']) : pick(ORDER_STATUSES),
    address: `${me.address}, ${me.city}, ${me.state} - ${me.pincode}`,
  });
}
orders.sort((a, b) => new Date(b.date) - new Date(a.date));

// ---------- withdrawals, fund requests, transfers ----------
const withdrawals = [
  { amount: 3000, days: 150, status: 'approved' },
  { amount: 2500, days: 96, status: 'approved' },
  { amount: 1500, days: 70, status: 'rejected', remark: 'Bank KYC not verified' },
  { amount: 4000, days: 40, status: 'approved' },
  { amount: 2000, days: 10, status: 'approved' },
  { amount: 2000, days: 2, status: 'pending' },
].map((w, index) => {
  const charges = Math.round(w.amount * ADMIN_CHARGE_RATE);
  return {
    id: `WDR${3301 + index}`,
    memberId: me.id,
    memberName: me.name,
    amount: w.amount,
    charges,
    net: w.amount - charges,
    requestedAt: daysAgo(w.days),
    processedAt: w.status === 'pending' ? null : daysAgo(w.days - 1),
    status: w.status,
    utr: w.status === 'approved' ? `UTR${between(10000000, 99999999)}` : null,
    remark: w.remark ?? null,
  };
});

const fundRequests = [
  { amount: 5000, days: 230, status: 'approved', mode: 'UPI' },
  { amount: 3000, days: 120, status: 'approved', mode: 'NEFT' },
  { amount: 2000, days: 18, status: 'rejected', mode: 'UPI', remark: 'UTR not found' },
  { amount: 2500, days: 1, status: 'pending', mode: 'UPI' },
].map((f, index) => ({
  id: `FR${2201 + index}`,
  memberId: me.id,
  memberName: me.name,
  amount: f.amount,
  mode: f.mode,
  utr: `${f.mode === 'UPI' ? 'UPI' : 'NEFT'}${between(100000000, 999999999)}`,
  requestedAt: daysAgo(f.days),
  status: f.status,
  remark: f.remark ?? null,
}));

const directIds = [...members.values()].filter((m) => m.sponsorId === me.id).map((m) => m.id);
const transfers = [
  { toId: directIds[0], amount: 1000, days: 140, remark: 'Activation support' },
  { toId: directIds[1], amount: 500, days: 45, remark: 'Product purchase' },
].map((t, index) => ({
  id: `TRF${880 + index}`,
  fromId: me.id,
  toId: t.toId,
  toName: members.get(t.toId)?.name ?? '—',
  amount: t.amount,
  date: daysAgo(t.days),
  remark: t.remark,
}));

// Income wallet → top-up wallet moves (the member funds activations from their earnings)
const conversions = [{ amount: 1000, days: 60 }].map((c, index) => ({
  id: `CNV${401 + index}`,
  memberId: me.id,
  amount: c.amount,
  date: daysAgo(c.days),
}));

// ---------- support tickets ----------
const tickets = [
  {
    id: 'TKT1042',
    memberId: me.id,
    memberName: me.name,
    kind: 'complaint',
    subject: 'Order ORD7103 delivered late',
    message: 'My order took 12 days to arrive. Please check with the courier partner.',
    createdAt: daysAgo(48),
    status: 'resolved',
    reply: 'Sorry for the delay. We have escalated this with our logistics partner.',
  },
  {
    id: 'TKT1077',
    memberId: me.id,
    memberName: me.name,
    kind: 'complaint',
    subject: 'PAN KYC still pending',
    message: 'I uploaded my PAN card three days ago, status still shows pending.',
    createdAt: daysAgo(2),
    status: 'open',
    reply: null,
  },
  {
    id: 'TKT1051',
    memberId: me.id,
    memberName: me.name,
    kind: 'suggestion',
    subject: 'Add combo packs',
    message: 'Please introduce family wellness combo packs with extra BV.',
    createdAt: daysAgo(33),
    status: 'resolved',
    reply: 'Thank you! Combo packs are planned for the next quarter.',
  },
];

// ---------- wallets (built from everything above) ----------
// Every member has two wallets, like a classic binary-plan back office:
// - income wallet: incentives credited at payout, spent on withdrawals and wallet purchases
// - top-up wallet: filled by approved fund requests, transfers and income conversions, spent on ID activations
function runningBalance(entries) {
  let balance = 0;
  return [...entries]
    .sort((a, b) => new Date(a.date) - new Date(b.date))
    .map((entry) => {
      balance += entry.type === 'credit' ? entry.amount : -entry.amount;
      return { ...entry, balance };
    })
    .reverse();
}

const numbered = (prefix, entries) =>
  entries.map((entry, index) => ({ id: `${prefix}${index + 1}`, ...entry }));

function buildLedger() {
  return runningBalance([
    // Opening balance keeps the running balance positive with the generated data
    {
      id: 'TXN0',
      date: daysAgo(282),
      description: 'Opening balance (joining bonus credit)',
      type: 'credit',
      amount: 15000,
      ref: '—',
      source: 'opening',
    },
    ...numbered('TXN', [
      ...incomes
        .filter((i) => i.memberId === me.id && i.status === 'paid' && i.net > 0)
        .map((i) => ({
          date: i.date,
          description: i.description,
          type: 'credit',
          amount: i.net,
          ref: i.id,
          source: i.type,
        })),
      ...withdrawals
        .filter((w) => w.status !== 'rejected')
        .map((w) => ({
          date: w.requestedAt,
          description: 'Withdrawal to bank account',
          type: 'debit',
          amount: w.amount,
          ref: w.id,
          source: 'withdrawal',
        })),
      ...orders
        .filter((o) => o.paymentMode === 'Wallet' && o.status !== 'cancelled')
        .map((o) => ({
          date: o.date,
          description: `Product purchase ${o.id}`,
          type: 'debit',
          amount: o.totalDp,
          ref: o.id,
          source: 'order',
        })),
      ...conversions
        .filter((c) => c.memberId === me.id)
        .map((c) => ({
          date: c.date,
          description: 'Moved to top-up wallet',
          type: 'debit',
          amount: c.amount,
          ref: c.id,
          source: 'conversion',
        })),
    ]),
  ]);
}

function buildTopupLedger() {
  const memberName = (id) => members.get(id)?.name ?? id;
  return runningBalance(
    numbered('TOP', [
      ...fundRequests
        .filter((f) => f.status === 'approved')
        .map((f) => ({
          date: f.requestedAt,
          description: `Fund added via ${f.mode} (${f.utr})`,
          type: 'credit',
          amount: f.amount,
          ref: f.id,
          source: 'fund-request',
        })),
      ...transfers
        .filter((t) => t.fromId === me.id || t.toId === me.id)
        .map((t) => {
          const sent = t.fromId === me.id;
          return {
            date: t.date,
            description: sent
              ? `Transfer to ${t.toName} (${t.toId})`
              : `Transfer from ${memberName(t.fromId)} (${t.fromId})`,
            type: sent ? 'debit' : 'credit',
            amount: t.amount,
            ref: t.id,
            source: 'transfer',
          };
        }),
      ...conversions
        .filter((c) => c.memberId === me.id)
        .map((c) => ({
          date: c.date,
          description: 'Received from income wallet',
          type: 'credit',
          amount: c.amount,
          ref: c.id,
          source: 'conversion',
        })),
      ...activations
        .filter((a) => a.paidBy === me.id)
        .map((a) => ({
          date: a.activatedAt,
          description: `ID activation ${a.memberId} — ${a.packageName}`,
          type: 'debit',
          amount: a.amount,
          ref: a.id,
          source: 'activation',
        })),
    ]),
  );
}

// ---------- admin-wide data (other members in the company) ----------
const otherMembers = Array.from({ length: 34 }, () => {
  const daysBack = between(1, 330);
  const active = chance(0.65);
  return {
    id: nextId(),
    ...randomPerson(),
    position: pick(['left', 'right']),
    sponsorId: 'AYU100001',
    joinedAt: daysAgo(daysBack),
    status: active ? 'active' : 'inactive',
    rankLevel: active ? pick([0, 0, 1, 1, 2, 3]) : 0,
    selfBv: active ? between(2, 30) * 50 : 0,
    leftBv: between(0, 400) * 50,
    rightBv: between(0, 400) * 50,
    kyc: { status: pick(['approved', 'approved', 'pending', 'pending', 'rejected', 'not_uploaded']) },
    wallet: between(0, 120) * 50,
    parentId: null,
    leftId: null,
    rightId: null,
    leftCount: 0,
    rightCount: 0,
    level: 0,
    restrictions: { ...NO_RESTRICTIONS },
  };
});

// One store for everyone: the demo member's tree and the rest of the company
otherMembers.forEach((m) => members.set(m.id, m));
for (const m of members.values()) {
  m.kycStatus = m.kyc?.status ?? m.kyc?.pan?.status ?? 'not_uploaded';
  if (m.status === 'active' && !m.activatedAt) m.activatedAt = m.joinedAt;
}

// ---------- incomes of the rest of the company (admin reports) ----------
const ANCHOR_INCOME_TYPES = ['matching-bonus', 'matching-bonus', 'retail-profit', 'monthly-growth'];
for (const m of members.values()) {
  if (m.id === me.id || m.status !== 'active') continue;
  for (let n = between(1, 4); n > 0; n--) {
    const type = pick(ANCHOR_INCOME_TYPES);
    const gross = type === 'monthly-growth' ? 1000 : between(2, 30) * 50;
    const name = INCENTIVE_TYPES.find((t) => t.id === type).name;
    addIncome(type, `${name} credit`, between(0, 90), gross, { memberId: m.id });
  }
}
incomes.sort((a, b) => new Date(b.date) - new Date(a.date));

// ---------- activations (ID top-ups) with kit delivery ----------
let activationSeq = 9000;
const activations = [...members.values()]
  .filter((m) => m.activatedAt)
  .sort((a, b) => new Date(a.activatedAt) - new Date(b.activatedAt))
  .map((m) => {
    const pkg = m.id === me.id ? ACTIVATION_PACKAGES[1] : pick(ACTIVATION_PACKAGES);
    const age = (today - new Date(m.activatedAt)) / DAY;
    const deliveryStatus = age > 10 ? 'delivered' : pick(['pending', 'dispatched']);
    return {
      id: `ACT${++activationSeq}`,
      memberId: m.id,
      memberName: m.name,
      packageId: pkg.id,
      packageName: pkg.name,
      amount: pkg.amount,
      bv: pkg.bv,
      mode: pick(['Wallet', 'Wallet', 'Admin', 'UPI']),
      activatedAt: m.activatedAt,
      deliveryStatus,
      deliveredAt: deliveryStatus === 'delivered' ? daysAgo(Math.max(0, Math.floor(age) - 5)) : null,
    };
  })
  .reverse();

// One downline ID the demo member activated from their own top-up wallet
const sponsoredActivation = activations.find((a) => {
  const age = (today - new Date(a.activatedAt)) / DAY;
  return a.memberId !== me.id && members.get(a.memberId)?.sponsorId === me.id && age > 30 && age < 110;
});
if (sponsoredActivation) {
  const pkg = ACTIVATION_PACKAGES[0];
  Object.assign(sponsoredActivation, {
    packageId: pkg.id,
    packageName: pkg.name,
    amount: pkg.amount,
    bv: pkg.bv,
    mode: 'Top-up wallet',
    paidBy: me.id,
  });
}

// Activates a free ID with a package: credits the package BV to the member and every upline leg, and
// records the activation (its joining kit waits for delivery). `paidBy` is the member whose top-up wallet
// paid for it; admin activations have none.
function activateId(member, pkg, { mode, paidBy = null }) {
  const now = new Date().toISOString();
  Object.assign(member, { status: 'active', activatedAt: now, selfBv: (member.selfBv ?? 0) + pkg.bv });
  let child = member;
  let upline = members.get(member.parentId);
  while (upline) {
    const key = upline.leftId === child.id ? 'leftBv' : 'rightBv';
    upline[key] = (upline[key] ?? 0) + pkg.bv;
    child = upline;
    upline = members.get(upline.parentId);
  }
  const activation = {
    id: `ACT${9001 + activations.length}`,
    memberId: member.id,
    memberName: member.name,
    packageId: pkg.id,
    packageName: pkg.name,
    amount: pkg.amount,
    bv: pkg.bv,
    mode,
    paidBy,
    activatedAt: now,
    deliveryStatus: 'pending',
    deliveredAt: null,
  };
  activations.unshift(activation);
  return activation;
}

// ---------- rank rewards (gifts) waiting for delivery ----------
let rewardSeq = 600;
const rewards = [];
for (const m of members.values()) {
  for (let level = 1; level <= (m.rankLevel ?? 0); level++) {
    const rank = rankByLevel(level);
    const achievedDays = m.id === me.id ? 205 : between(1, 200);
    const delivered = achievedDays > 25 || chance(0.3);
    rewards.push({
      id: `RWD${++rewardSeq}`,
      memberId: m.id,
      memberName: m.name,
      rankLevel: level,
      rankName: rank.name,
      gift: rank.gift,
      achievedAt: daysAgo(achievedDays),
      status: delivered ? 'delivered' : 'pending',
      deliveredAt: delivered ? daysAgo(Math.max(0, achievedDays - 7)) : null,
      remark: delivered ? 'Handed over at branch' : null,
    });
  }
}
rewards.sort((a, b) => new Date(b.achievedAt) - new Date(a.achievedAt));

// ---------- company masters ----------
const masters = {
  countries: [
    { id: 'IN', name: 'India', code: '+91', active: true },
    { id: 'NP', name: 'Nepal', code: '+977', active: true },
  ],
  states: [...new Set(PLACES.map(([, state]) => state))].map((name, index) => ({
    id: `ST${101 + index}`,
    name,
    countryId: 'IN',
    active: true,
  })),
  cities: [],
  // Company accounts members pay into (fund requests, activations). Placeholder details.
  banks: [
    {
      id: 'BNK1',
      bankName: 'State Bank of India',
      accountName: 'Ayuvexa Lifecare Pvt. Ltd.',
      accountNumber: '39876543210',
      ifsc: 'SBIN0001234',
      branch: 'Hazratganj, Lucknow',
      upi: 'ayuvexa@sbi',
      active: true,
    },
    {
      id: 'BNK2',
      bankName: 'HDFC Bank',
      accountName: 'Ayuvexa Lifecare Pvt. Ltd.',
      accountNumber: '50200012345678',
      ifsc: 'HDFC0000456',
      branch: 'Gomti Nagar, Lucknow',
      upi: '',
      active: false,
    },
  ],
};
masters.cities = PLACES.map(([name, state], index) => ({
  id: `CT${201 + index}`,
  name,
  stateId: masters.states.find((s) => s.name === state).id,
  active: true,
}));

// ---------- website enquiries (public contact form) ----------
const enquiries = [
  ['Distributorship in Patna', 'I want to start the business in Patna. Please share joining details.', 1],
  ['Bulk order for agriculture products', 'Need a quote for 50 units of the organic growth promoter.', 4],
  ['Product availability', 'Is the herbal hair oil available for home delivery in Guwahati?', 9],
  ['Business plan presentation', 'Can someone explain the matching bonus over a call?', 21],
].map(([subject, message, days], index) => {
  const person = randomPerson();
  return {
    id: `ENQ${3001 + index}`,
    name: person.name,
    email: person.email,
    mobile: person.mobile,
    subject,
    message,
    createdAt: daysAgo(days),
    status: days > 7 ? 'resolved' : 'open',
    reply: days > 7 ? 'Our team called and shared the details.' : null,
  };
});

// ---------- login credentials (issued by the admin) ----------
// memberId → { password, mustChangePassword, issuedAt }. Seeded members other than the demo member have
// no login yet: the admin issues one from Members → Manage. A real backend stores only password hashes.
const credentials = new Map([
  [DEMO_MEMBER_ID, { password: DEMO_MEMBER_PASSWORD, mustChangePassword: false, issuedAt: daysAgo(283) }],
]);

// Binary placement: walk down the chosen leg from the sponsor to the first free slot (extreme left/right),
// then bump the left/right counts of every upline member.
function placeInTree(member, sponsorId, side) {
  let parent = members.get(sponsorId);
  while (parent[`${side}Id`]) parent = members.get(parent[`${side}Id`]);
  parent[`${side}Id`] = member.id;
  Object.assign(member, { parentId: parent.id, position: side, level: (parent.level ?? 0) + 1 });

  let child = member;
  let upline = parent;
  while (upline) {
    const key = upline.leftId === child.id ? 'leftCount' : 'rightCount';
    upline[key] = (upline[key] ?? 0) + 1;
    child = upline;
    upline = members.get(upline.parentId);
  }
}

// Creates a new (inactive) member and places them in the binary tree under the sponsor.
// Sponsors outside the tree (the company) get the member as a top-level ID.
function addMember({ sponsorId, position, bank, nominee, ...profile }) {
  const sponsor = members.get(sponsorId);
  const member = {
    id: nextId(),
    address: '',
    ...profile,
    sponsorId: sponsor?.id ?? COMPANY_ID,
    sponsorName: sponsor?.name ?? COMPANY_NAME,
    position,
    parentId: null,
    leftId: null,
    rightId: null,
    leftCount: 0,
    rightCount: 0,
    leftBv: 0,
    rightBv: 0,
    level: 0,
    joinedAt: new Date().toISOString(),
    activatedAt: null,
    status: 'inactive',
    rankLevel: 0,
    selfBv: 0,
    kyc: {
      aadhaar: { status: 'not_uploaded' },
      pan: { status: 'not_uploaded' },
      bank: { status: 'not_uploaded' },
    },
    kycStatus: 'not_uploaded',
    bank: { ...bank },
    nominee: { ...nominee },
    restrictions: { ...NO_RESTRICTIONS },
  };
  members.set(member.id, member);
  if (sponsor) placeInTree(member, sponsor.id, position);
  return member;
}

const adminWithdrawals = [
  ...withdrawals,
  ...otherMembers.slice(0, 14).map((m, index) => {
    const amount = between(10, 120) * 50;
    const charges = Math.round(amount * ADMIN_CHARGE_RATE);
    const status = pick(['pending', 'pending', 'approved', 'approved', 'rejected']);
    return {
      id: `WDR${3400 + index}`,
      memberId: m.id,
      memberName: m.name,
      amount,
      charges,
      net: amount - charges,
      requestedAt: daysAgo(between(0, 30)),
      processedAt: status === 'pending' ? null : daysAgo(between(0, 3)),
      status,
      utr: status === 'approved' ? `UTR${between(10000000, 99999999)}` : null,
      remark: status === 'rejected' ? 'Bank details mismatch' : null,
    };
  }),
];

const adminFundRequests = [
  ...fundRequests,
  ...otherMembers.slice(10, 20).map((m, index) => ({
    id: `FR${2300 + index}`,
    memberId: m.id,
    memberName: m.name,
    amount: between(10, 100) * 100,
    mode: pick(['UPI', 'NEFT', 'IMPS']),
    utr: `UPI${between(100000000, 999999999)}`,
    requestedAt: daysAgo(between(0, 20)),
    status: pick(['pending', 'pending', 'approved', 'rejected']),
    remark: null,
  })),
];

const adminOrders = [
  ...orders,
  ...otherMembers.slice(5, 25).map((m, index) => {
    const item = pick(PRODUCTS);
    const qty = between(1, 4);
    return {
      id: `ORD${7300 + index}`,
      memberId: m.id,
      memberName: m.name,
      date: daysAgo(between(0, 60)),
      items: [{ productId: item.id, name: item.name, qty, dp: item.dp, mrp: item.mrp, bv: item.bv }],
      totalDp: item.dp * qty,
      totalBv: item.bv * qty,
      paymentMode: pick(['Wallet', 'UPI', 'Card']),
      status: pick(['processing', 'shipped', 'delivered', 'delivered', 'cancelled']),
      address: `${m.city}, ${m.state}`,
    };
  }),
];

const adminTickets = [
  ...tickets,
  ...otherMembers.slice(2, 9).map((m, index) => ({
    id: `TKT${1100 + index}`,
    memberId: m.id,
    memberName: m.name,
    kind: pick(['complaint', 'complaint', 'suggestion']),
    subject: pick([
      'Payout not received',
      'Wrong product delivered',
      'Unable to update bank details',
      'Add more agriculture products',
      'Genealogy not showing new member',
    ]),
    message: 'Please look into this at the earliest.',
    createdAt: daysAgo(between(0, 25)),
    status: pick(['open', 'open', 'resolved']),
    reply: null,
  })),
];

// ---------- join requests (public sign-ups waiting for the admin to issue credentials) ----------
const joinRequests = [
  { days: 0, sponsorId: DEMO_MEMBER_ID, position: 'right' },
  { days: 1, sponsorId: DEMO_MEMBER_ID, position: 'left' },
  { days: 3, sponsorId: '', position: 'left' },
].map((r, index) => {
  const person = randomPerson();
  return {
    id: `JR${5001 + index}`,
    ...person,
    dob: `199${index}-0${index + 3}-1${index}`,
    gender: index === 1 ? 'Female' : 'Male',
    pincode: `22600${index + 1}`,
    sponsorId: r.sponsorId || COMPANY_ID,
    sponsorName: members.get(r.sponsorId)?.name ?? COMPANY_NAME,
    position: r.position,
    requestedAt: daysAgo(r.days),
    status: 'pending',
    memberId: null,
    remark: null,
  };
});

const products = PRODUCTS.map((p) => ({ ...p }));
matching.reverse();

// ---------- persistence ----------
// Member-side lists hold the same objects as the admin lists (an approval shows up on both sides), so the
// snapshot stores them as IDs and re-links them on load. Arrays and maps are refilled in place because the
// ledger builder and the store below hold references to them.
const SNAPSHOT_VERSION = 3;
const refill = (target, items) => target.splice(0, target.length, ...items);
const ids = (list) => list.map((item) => item.id);
const relink = (saved, source) => saved.map((id) => source.find((item) => item.id === id)).filter(Boolean);

function snapshot() {
  return {
    version: SNAPSHOT_VERSION,
    idSeq,
    members: [...members.values()],
    credentials: [...credentials.entries()],
    joinRequests,
    incomes,
    matching,
    products,
    transfers,
    conversions,
    activations,
    rewards,
    masters,
    enquiries,
    admin: {
      withdrawals: adminWithdrawals,
      fundRequests: adminFundRequests,
      orders: adminOrders,
      tickets: adminTickets,
    },
    mine: {
      withdrawals: ids(withdrawals),
      fundRequests: ids(fundRequests),
      orders: ids(orders),
      tickets: ids(tickets),
    },
  };
}

function hydrate(saved) {
  if (saved?.version !== SNAPSHOT_VERSION) return;
  idSeq = saved.idSeq;
  members.clear();
  saved.members.forEach((m) => members.set(m.id, m));
  credentials.clear();
  saved.credentials.forEach(([id, value]) => credentials.set(id, value));
  refill(joinRequests, saved.joinRequests);
  refill(incomes, saved.incomes);
  refill(matching, saved.matching);
  refill(products, saved.products);
  refill(transfers, saved.transfers);
  refill(conversions, saved.conversions);
  refill(activations, saved.activations);
  refill(rewards, saved.rewards);
  refill(enquiries, saved.enquiries);
  Object.keys(masters).forEach((kind) => refill(masters[kind], saved.masters[kind]));
  refill(adminWithdrawals, saved.admin.withdrawals);
  refill(adminFundRequests, saved.admin.fundRequests);
  refill(adminOrders, saved.admin.orders);
  refill(adminTickets, saved.admin.tickets);
  refill(withdrawals, relink(saved.mine.withdrawals, adminWithdrawals));
  refill(fundRequests, relink(saved.mine.fundRequests, adminFundRequests));
  refill(orders, relink(saved.mine.orders, adminOrders));
  refill(tickets, relink(saved.mine.tickets, adminTickets));
}

try {
  hydrate(storage.get(STORAGE_KEYS.MOCK_DB));
} catch {
  // Corrupt or outdated snapshot: fall back to the generated seed
}

// Single mutable store used by the mock services
export const db = {
  members,
  // Everyone in the company, newest data included (same objects as `members`)
  get allMembers() {
    return [...members.values()];
  },
  credentials,
  joinRequests,
  incomes,
  matching,
  orders,
  withdrawals,
  fundRequests,
  transfers,
  tickets,
  products,
  activations,
  rewards,
  masters,
  enquiries,
  admin: {
    withdrawals: adminWithdrawals,
    fundRequests: adminFundRequests,
    orders: adminOrders,
    tickets: adminTickets,
  },
  conversions,
  ledger: buildLedger(),
  topupLedger: buildTopupLedger(),
  // Call after anything that moves money (approvals, transfers, activations…)
  rebuildLedger() {
    this.ledger = buildLedger();
    this.topupLedger = buildTopupLedger();
  },
  persist() {
    storage.set(STORAGE_KEYS.MOCK_DB, snapshot());
  },
  addMember,
  activateId,
  subtreeIds,
  nextId,
  daysAgo,
};

export default db;
