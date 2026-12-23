import { PERMISSIONS as P } from '@/config/permissions';
import { ADMIN_CHARGE_RATE, MIN_WITHDRAWAL } from '@/mocks/company';
import { DEMO_MEMBER_ID, db } from '@/mocks/db';
import { authorize } from '@/services/authz';
import { ApiError, mockRequest } from '@/services/mock';
import { getMember, ledgerFor, walletBalance } from '@/services/memberService';

const own = (list, memberId) => list.filter((item) => item.memberId === memberId);
const newest = (list, key) => [...list].sort((a, b) => new Date(b[key]) - new Date(a[key]));

function assertFunds(memberId, amount) {
  if (memberId !== DEMO_MEMBER_ID || amount > walletBalance(memberId)) {
    throw new ApiError('Insufficient wallet balance', 422);
  }
}

const walletService = {
  getSummary: (memberId) =>
    mockRequest(() => {
      authorize(P.WALLET_VIEW, { memberId });
      const ledger = ledgerFor(memberId);
      return {
        balance: walletBalance(memberId),
        credited: ledger.filter((t) => t.type === 'credit').reduce((s, t) => s + t.amount, 0),
        debited: ledger.filter((t) => t.type === 'debit').reduce((s, t) => s + t.amount, 0),
        pendingWithdrawal: own(db.withdrawals, memberId)
          .filter((w) => w.status === 'pending')
          .reduce((s, w) => s + w.amount, 0),
      };
    }),

  getLedger: (memberId) =>
    mockRequest(() => {
      authorize(P.WALLET_VIEW, { memberId });
      return ledgerFor(memberId);
    }),

  getFundRequests: (memberId) =>
    mockRequest(() => {
      authorize(P.WALLET_VIEW, { memberId });
      return newest(own(db.fundRequests, memberId), 'requestedAt');
    }),

  requestFund: (memberId, { amount, mode, utr }) =>
    mockRequest(() => {
      authorize(P.WALLET_FUND_REQUEST, { memberId });
      const member = getMember(memberId);
      const request = {
        id: `FR${2400 + db.admin.fundRequests.length}`,
        memberId,
        memberName: member.name,
        amount: Number(amount),
        mode,
        utr,
        requestedAt: new Date().toISOString(),
        status: 'pending',
        remark: null,
      };
      db.fundRequests.push(request);
      db.admin.fundRequests.push(request);
      return request;
    }),

  getTransfers: (memberId) =>
    mockRequest(() => {
      authorize(P.WALLET_VIEW, { memberId });
      return newest(
        db.transfers.filter((t) => t.fromId === memberId),
        'date',
      );
    }),

  transfer: (memberId, { toId, amount, remark }) =>
    mockRequest(() => {
      authorize(P.WALLET_TRANSFER, { memberId });
      const receiver = getMember(toId.trim().toUpperCase());
      if (receiver.id === memberId) throw new ApiError('You cannot transfer to your own ID', 422);
      assertFunds(memberId, Number(amount));
      const transfer = {
        id: `TRF${900 + db.transfers.length}`,
        fromId: memberId,
        toId: receiver.id,
        toName: receiver.name,
        amount: Number(amount),
        date: new Date().toISOString(),
        remark,
      };
      db.transfers.push(transfer);
      db.rebuildLedger();
      return transfer;
    }),

  getWithdrawals: (memberId) =>
    mockRequest(() => {
      authorize(P.WALLET_VIEW, { memberId });
      return newest(own(db.withdrawals, memberId), 'requestedAt');
    }),

  withdraw: (memberId, { amount }) =>
    mockRequest(() => {
      authorize(P.WALLET_WITHDRAW, { memberId });
      const value = Number(amount);
      const member = getMember(memberId);
      if (value < MIN_WITHDRAWAL) throw new ApiError(`Minimum withdrawal is ₹${MIN_WITHDRAWAL}`, 422);
      if (member.kyc?.bank?.status !== 'approved' && member.kyc?.aadhaar?.status !== 'approved') {
        throw new ApiError('Complete your KYC before requesting a withdrawal', 422);
      }
      assertFunds(memberId, value);
      const charges = Math.round(value * ADMIN_CHARGE_RATE);
      const request = {
        id: `WDR${3500 + db.admin.withdrawals.length}`,
        memberId,
        memberName: member.name,
        amount: value,
        charges,
        net: value - charges,
        requestedAt: new Date().toISOString(),
        processedAt: null,
        status: 'pending',
        utr: null,
        remark: null,
      };
      db.withdrawals.push(request);
      db.admin.withdrawals.push(request);
      db.rebuildLedger();
      return request;
    }),
};

export default walletService;
