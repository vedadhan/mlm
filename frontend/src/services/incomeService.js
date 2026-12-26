import { get, path } from '@/services/api/request';

const incomeService = {
  list: (memberId, { type, status } = {}) => get(path`/members/${memberId}/incomes`, { type, status }),
  // Closing-by-closing matching calculation with carry forward
  matching: (memberId) => get(path`/members/${memberId}/matching`),
};

export default incomeService;
