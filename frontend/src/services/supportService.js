import { get, path, post } from '@/services/api/request';

const supportService = {
  getTickets: (memberId) => get(path`/members/${memberId}/tickets`),
  createTicket: (memberId, { kind, subject, message }) =>
    post(path`/members/${memberId}/tickets`, { kind, subject, message }),
  // Public contact form: saved for the admin under Support → View Enquiry
  sendEnquiry: ({ name, email, mobile, subject, message }) =>
    post('/enquiries', { name, email, mobile, subject, message }),
  // Active company bank accounts (Company → Manage Bank), shown where members pay in
  getCompanyBanks: () => get('/company-banks'),
};

export default supportService;
