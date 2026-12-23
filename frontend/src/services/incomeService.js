import { DEMO_MEMBER_ID, db } from '@/mocks/db';
import { mockRequest } from '@/services/mock';
import { incomesFor } from '@/services/memberService';

const incomeService = {
  list: (memberId, { type, status } = {}) =>
    mockRequest(() =>
      incomesFor(memberId).filter((i) => (!type || i.type === type) && (!status || i.status === status)),
    ),

  // Week-by-week matching calculation with carry forward
  matching: (memberId) => mockRequest(() => (memberId === DEMO_MEMBER_ID ? db.matching : [])),
};

export default incomeService;
