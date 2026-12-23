import { PERMISSIONS as P } from '@/config/permissions';
import { db } from '@/mocks/db';
import { authorize } from '@/services/authz';
import { mockRequest } from '@/services/mock';
import { getMember } from '@/services/memberService';

const supportService = {
  getTickets: (memberId) =>
    mockRequest(() => {
      authorize(P.SUPPORT_USE, { memberId });
      return db.tickets
        .filter((t) => t.memberId === memberId)
        .sort((a, b) => new Date(b.createdAt) - new Date(a.createdAt));
    }),

  createTicket: (memberId, { kind, subject, message }) =>
    mockRequest(() => {
      authorize(P.SUPPORT_USE, { memberId });
      const ticket = {
        id: `TKT${1200 + db.admin.tickets.length}`,
        memberId,
        memberName: getMember(memberId).name,
        kind,
        subject,
        message,
        createdAt: new Date().toISOString(),
        status: 'open',
        reply: null,
      };
      db.tickets.push(ticket);
      db.admin.tickets.push(ticket);
      return ticket;
    }),

  // Public contact form
  sendEnquiry: () => mockRequest(() => ({ message: 'Thank you! Our team will get back to you shortly.' })),
};

export default supportService;
