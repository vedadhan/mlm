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
  // Public contact form: saved for the admin under Support → View Enquiry
  sendEnquiry: ({ name, email, mobile, subject, message }) =>
    mockRequest(() => {
      const enquiry = {
        id: `ENQ${3001 + db.enquiries.length}`,
        name: name.trim(),
        email: email.trim().toLowerCase(),
        mobile,
        subject: subject.trim() || 'General enquiry',
        message: message.trim(),
        createdAt: new Date().toISOString(),
        status: 'open',
        reply: null,
      };
      db.enquiries.unshift(enquiry);
      return { message: 'Thank you! Our team will get back to you shortly.' };
    }),

  // Active company bank accounts (Company → Manage Bank), shown where members pay in
  getCompanyBanks: () => mockRequest(() => db.masters.banks.filter((b) => b.active)),
};

export default supportService;
