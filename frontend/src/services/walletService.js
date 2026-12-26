import { get, path, postOnce } from '@/services/api/request';

const walletService = {
  getSummary: (memberId) => get(path`/members/${memberId}/wallet`),
  getLedger: (memberId) => get(path`/members/${memberId}/wallet/ledger`),

  // ---------- top-up (activation) wallet ----------
  getTopupSummary: (memberId) => get(path`/members/${memberId}/topup-wallet`),
  getTopupLedger: (memberId) => get(path`/members/${memberId}/topup-wallet/ledger`),

  // ---------- shopping wallet: pays part of an own order ----------
  getShoppingSummary: (memberId) => get(path`/members/${memberId}/shopping-wallet`),
  getShoppingLedger: (memberId) => get(path`/members/${memberId}/shopping-wallet/ledger`),

  getConversions: (memberId) => get(path`/members/${memberId}/conversions`),
  // Moves earned income into the top-up wallet so it can pay for activations
  convertToTopup: (memberId, { amount }) => postOnce(path`/members/${memberId}/conversions`, { amount }),

  getFundRequests: (memberId) => get(path`/members/${memberId}/fund-requests`),
  requestFund: (memberId, { amount, mode, utr }) =>
    postOnce(path`/members/${memberId}/fund-requests`, { amount: Number(amount), mode, utr }),
  getTransfers: (memberId) => get(path`/members/${memberId}/transfers`),
  transfer: (memberId, { toId, amount, remark }) =>
    postOnce(path`/members/${memberId}/transfers`, { toId, amount: Number(amount), remark }),
  getWithdrawals: (memberId) => get(path`/members/${memberId}/withdrawals`),
  withdraw: (memberId, { amount }) => postOnce(path`/members/${memberId}/withdrawals`, { amount }),
};

export default walletService;
