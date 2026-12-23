import { PERMISSIONS as P } from '@/config/permissions';
import { DEMO_MEMBER_ID, db } from '@/mocks/db';
import { authorize } from '@/services/authz';
import { mockRequest } from '@/services/mock';
import { incomesFor } from '@/services/memberService';

const incomeService = {
  list: (memberId, { type, status } = {}) =>
    mockRequest(() => {
      authorize(P.INCOME_VIEW, { memberId });
      return incomesFor(memberId).filter(
        (i) => (!type || i.type === type) && (!status || i.status === status),
      );
    }),

  // Week-by-week matching calculation with carry forward
  matching: (memberId) =>
    mockRequest(() => {
      authorize(P.INCOME_VIEW, { memberId });
      return memberId === DEMO_MEMBER_ID ? db.matching : [];
    }),
};

export default incomeService;
