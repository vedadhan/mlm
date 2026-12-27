// Company content taken from the Ayuvexa Lifecare business presentation.
export const COMPANY = Object.freeze({
  name: 'Ayuvexa Lifecare',
  legalName: 'Ayuvexa Lifecare Pvt. Ltd.',
  slug: 'ayuvexalifecarepvtlimited',
  tagline: 'Innovating care for a better tomorrow',
  motto: 'Natural Harmony for Life',
  // In parts, so that spam bots do not find them in the website's files. Read them with utils/contact.js.
  emailParts: ['ayuvexalifecarepvtlimited', 'gmail.com'],
  website: 'www.ayuvexa.com',
  websiteUrl: 'https://www.ayuvexa.com',
  // Placeholder contact details — replace with real values when available
  phoneParts: ['+91', '98765', '43210'],
  address: 'Registered Office, India',
  logo: '/logo.jpeg',
  founder: { name: 'Ankit Vaishno', title: 'Co-Founder & CEO' },
  memberIdPrefix: 'AYU',
});

export const ABOUT_TEXT = [
  'Welcome to the Ayuvexa Lifecare. We would like to give you an excellent insight about our company and its capabilities. Our overall business attitude is shaped by our overall value care.',
  'The people of Ayuvexa Lifecare understand that, on the long time run, success in business can only be achieved if a company takes adequate care of product quality, prices and the customers.',
];

export const VISION_TEXT =
  'Our Vision is to create Awareness about the Direct Selling Industries to each & every People who are Connected with this Business.';

export const MISSION_TEXT =
  'Ayuvexa Lifecare provides a fantastic business opportunity for its Ayurvedic wellness associates to become a part of the greatest and unique healthcare business in the world of direct marketing, fulfilling their dreams for financial freedom, success, prosperity and happiness.';

export const BUSINESS_PLAN_TEXT = [
  'Ayuvexa Lifecare Plan is a business opportunity that allows you to set up your own business to distribute products by creating and training a team to further your reach. Incentives are paid on the sales of products. Ayuvexa Lifecare Private Limited offers a rewarding system of compensation to those who invest their efforts in the business.',
  'Anybody who wants to start an independent business can become an Independent Distributor of Ayuvexa Lifecare Private Limited. To become an Independent Distributor, one has to register himself/herself as a customer with the company by filling a simple registration form free of cost and purchase products for personal consumption.',
  'Once a customer is satisfied with the quality of Ayuvexa Lifecare products, he / she may refer these products to prospect customers and earn financial benefits in the form of incentives and rewards. To earn these incentives and rewards, customer has to become an Independent Distributor by accepting the contract and has to abide by the terms & conditions of Ayuvexa Lifecare Private Limited.',
];

export const RETAIL_PROFIT = Object.freeze({
  min: 10,
  max: 40,
  text: 'Selling products directly to the customers is the first step to success and building a solid foundation for your business. Retail selling is the surest method of earning immediate income even as you build a long-term business and satisfied customers. Retail profit is the margin between the Distributor Price (DP) and the Maximum Retail Price (MRP).',
  example: { mrp: 1500, dp: 900 },
});

// Fixed because the menu and routes are built from it; the IDs match the API's income types.
// Everything else about the plan (ranks, packages, categories, rates) comes from the API: see hooks/usePlan.
export const INCENTIVE_TYPES = Object.freeze([
  { id: 'retail-profit', name: 'Retail Profit', short: 'Up to 40% margin on MRP', icon: 'Tag' },
  {
    id: 'direct-referral',
    name: 'Direct Referral Bonus',
    short: 'On purchases by members you sponsor',
    icon: 'UserPlus',
  },
  { id: 'matching-bonus', name: 'Weekly Matching Bonus', short: 'Paid weekly on matched BV', icon: 'Scale' },
  { id: 'rank-award', name: 'Rank Achievement Award', short: 'Gifts on every rank', icon: 'Award' },
  { id: 'growth-bonus', name: 'One Time Growth Bonus', short: 'On rank promotion', icon: 'TrendingUp' },
  { id: 'bonanza', name: 'AYUVEXA Bonanza', short: 'Seasonal offers & contests', icon: 'PartyPopper' },
  { id: 'monthly-growth', name: 'Monthly Growth Bonus', short: 'On rank maintenance', icon: 'CalendarCheck' },
]);

// Shown on the FAQ page and given to search engines and AI assistants, which quote it: keep every answer true
export const FAQ = Object.freeze([
  {
    question: 'What is Ayuvexa Lifecare?',
    answer: `${COMPANY.legalName} is a direct selling company for Ayurvedic wellness products. Its official website is ${COMPANY.websiteUrl}. ${COMPANY.founder.name} is its ${COMPANY.founder.title}.`,
  },
  {
    question: 'What products does Ayuvexa Lifecare sell?',
    answer:
      'Ayuvexa Lifecare products come in six categories: health care, skin care, hair care, oral care, agriculture care and home care.',
  },
  {
    question: 'How can I buy Ayuvexa Lifecare products?',
    answer:
      'Browse the products on the website, register free of cost and sign in to order. Members buy at the Distributor Price (DP), which is lower than the Maximum Retail Price (MRP).',
  },
  {
    question: 'Is there a joining fee?',
    answer: 'No. Registration with Ayuvexa Lifecare is free of cost.',
  },
  {
    question: 'How do Independent Distributors earn?',
    answer: `Incentives are paid on the sales of products, never on joining. Distributors can earn a retail profit of ${RETAIL_PROFIT.min}% to ${RETAIL_PROFIT.max}% on the MRP, and further incentives on the product purchases of their team.`,
  },
  {
    question: 'Is an income guaranteed?',
    answer:
      'No. Incentives depend entirely on product sales made by you and your team. No income is guaranteed, and there is no income for merely enrolling members.',
  },
  {
    question: 'Which documents are needed to receive incentives?',
    answer: 'Complete KYC with your Aadhaar card, PAN card and bank passbook.',
  },
  {
    question: 'How can I contact Ayuvexa Lifecare?',
    answer: `Use the contact form on ${COMPANY.websiteUrl}/contact. The email address and phone number are on the same page.`,
  },
]);

export const KYC_DOCUMENTS = Object.freeze([
  { id: 'aadhaar', name: 'Aadhaar Card', purpose: 'Address proof' },
  { id: 'pan', name: 'PAN Card', purpose: 'Age proof' },
  { id: 'bank', name: 'Bank Passbook', purpose: 'For incentive payout' },
]);
