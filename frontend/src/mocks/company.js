// Company content taken from the Ayuvexa Lifecare business presentation.
export const COMPANY = Object.freeze({
  name: 'Ayuvexa Lifecare',
  legalName: 'Ayuvexa Lifecare Pvt. Ltd.',
  slug: 'ayuvexalifecarepvtlimited',
  tagline: 'Innovating care for a better tomorrow',
  motto: 'Natural Harmony for Life',
  email: 'ayuvexalifecarepvtlimited@gmail.com',
  website: 'www.ayuvexa.com',
  websiteUrl: 'https://www.ayuvexa.com',
  // Mock contact details — replace with real values when available
  phone: '+91 98765 43210',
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

export const CATEGORIES = Object.freeze([
  { id: 'health-care', name: 'Health Care', icon: 'HeartPulse', tone: '#e7a93b' },
  { id: 'skin-care', name: 'Skin Care', icon: 'Sparkles', tone: '#d98c7a' },
  { id: 'hair-care', name: 'Hair Care', icon: 'Wind', tone: '#7a9bd9' },
  { id: 'oral-care', name: 'Oral Care', icon: 'Smile', tone: '#5fb3b3' },
  { id: 'agriculture-care', name: 'Agriculture Care', icon: 'Sprout', tone: '#6aa84f' },
  { id: 'home-care', name: 'Home Care', icon: 'House', tone: '#8e7cc3' },
]);

export const INCENTIVE_TYPES = Object.freeze([
  { id: 'retail-profit', name: 'Retail Profit', short: 'Up to 40% margin on MRP', icon: 'Tag' },
  { id: 'matching-bonus', name: 'Weekly Matching Bonus', short: 'Paid weekly on matched BV', icon: 'Scale' },
  { id: 'rank-award', name: 'Rank Achievement Award', short: 'Gifts on every rank', icon: 'Award' },
  { id: 'growth-bonus', name: 'One Time Growth Bonus', short: 'On rank promotion', icon: 'TrendingUp' },
  { id: 'bonanza', name: 'AYUVEXA Bonanza', short: 'Seasonal offers & contests', icon: 'PartyPopper' },
  { id: 'monthly-growth', name: 'Monthly Growth Bonus', short: 'On rank maintenance', icon: 'CalendarCheck' },
]);

export const KYC_DOCUMENTS = Object.freeze([
  { id: 'aadhaar', name: 'Aadhaar Card', purpose: 'Address proof' },
  { id: 'pan', name: 'PAN Card', purpose: 'Age proof' },
  { id: 'bank', name: 'Bank Passbook', purpose: 'For incentive payout' },
]);

// Rank ladder. Amounts are BV, except growthBonus (₹) and qualifyDp (self repurchase in DP).
// prettier-ignore
export const RANKS = Object.freeze([
  { level: 1, name: 'AYU-Spark', qualifyDp: 2500, selfBv: 500, promoBv: 7000, growthBonus: 1000, maintBv: 1500, maintBonus: 1000, gift: 'Coffee Mug', giftIcon: 'Coffee' },
  { level: 2, name: 'AYU-Crystel', qualifyDp: 5000, selfBv: 1000, promoBv: 15000, growthBonus: 2500, maintBv: 4500, maintBonus: 2500, gift: 'T-Shirt', giftIcon: 'Shirt' },
  { level: 3, name: 'AYU-Pearl', qualifyDp: 10000, selfBv: 1500, promoBv: 50000, growthBonus: 5000, maintBv: 12500, maintBonus: 5000, gift: 'Company Bag', giftIcon: 'Backpack' },
  { level: 4, name: 'AYU-Gold', selfBv: 2500, promoBv: 90000, growthBonus: 10000, maintBv: 25000, maintBonus: 10000, gift: 'Suit Length', giftIcon: 'Shirt' },
  { level: 5, name: 'AYU-Elite', selfBv: 3000, promoBv: 180000, growthBonus: 20000, maintBv: 50000, maintBonus: 20000, gift: 'Mixer Grinder', giftIcon: 'CookingPot' },
  { level: 6, name: 'AYU-Imperial', selfBv: 4000, promoBv: 450000, growthBonus: 40000, maintBv: 100000, maintBonus: 40000, gift: 'Water Heater', giftIcon: 'Flame' },
  { level: 7, name: 'AYU-Master', selfBv: 4000, promoBv: 900000, growthBonus: 100000, maintBv: 250000, maintBonus: 100000, gift: 'Water Purifier', giftIcon: 'Droplets' },
  { level: 8, name: 'AYU-Legend', selfBv: 4000, promoBv: 2000000, growthBonus: 200000, maintBv: 550000, maintBonus: 200000, gift: 'Refrigerator', giftIcon: 'Refrigerator' },
  { level: 9, name: 'AYU-Emperor', selfBv: 4500, promoBv: 5000000, growthBonus: 400000, maintBv: 1250000, maintBonus: 400000, gift: 'Air Conditioner', giftIcon: 'AirVent' },
  { level: 10, name: 'AYU-Grand Master', selfBv: 5000, promoBv: 10000000, growthBonus: 800000, maintBv: 2700000, maintBonus: 800000, gift: 'Trip 2N/3D (Gangtok)', giftIcon: 'Mountain' },
  { level: 11, name: 'AYU-Amrit', selfBv: 5000, promoBv: 30000000, growthBonus: 1500000, maintBv: 8000000, maintBonus: 1500000, gift: 'Trip 2N/3D (Goa)', giftIcon: 'Palmtree' },
  { level: 12, name: 'AYU-Shakti', selfBv: 5000, promoBv: 60000000, growthBonus: 3000000, maintBv: 19000000, maintBonus: 3000000, gift: 'Trip 2N/3D (Nepal)', giftIcon: 'MountainSnow' },
  { level: 13, name: 'AYU-Tejas', selfBv: 5000, promoBv: 100000000, growthBonus: 5000000, maintBv: 38500000, maintBonus: 5000000, gift: 'Trip 2N/3D (Thailand)', giftIcon: 'Plane' },
  { level: 14, name: 'AYU-Ojas', selfBv: 5000, promoBv: 200000000, growthBonus: 10000000, maintBv: 76000000, maintBonus: 10000000, gift: 'Trip 3N/4D (New York) with couple', giftIcon: 'Plane' },
  { level: 15, name: 'AYU-Agni', selfBv: 5000, promoBv: 400000000, growthBonus: 20000000, maintBv: 155000000, maintBonus: 20000000, gift: 'Trip 4N/5D (Dubai) with couple', giftIcon: 'Plane' },
]);

export const rankByLevel = (level) => RANKS.find((rank) => rank.level === level) ?? null;

// Weekly matching bonus in ₹ per matched BV. Not specified in the presentation — mock value until confirmed.
export const MATCHING_INCOME_PER_BV = 1;
export const MIN_WITHDRAWAL = 500;
export const ADMIN_CHARGE_RATE = 0.05;
export const TDS_RATE = 0.02;

// ID activation (top-up) packages. Amounts follow the rank qualification DP above — placeholders until
// the company confirms its joining kits.
export const ACTIVATION_PACKAGES = Object.freeze([
  { id: 'starter', name: 'Starter Wellness Kit', amount: 2500, bv: 500 },
  { id: 'family', name: 'Family Care Kit', amount: 5000, bv: 1000 },
  { id: 'premium', name: 'Premium Lifecare Kit', amount: 10000, bv: 1500 },
]);

export const packageById = (id) => ACTIVATION_PACKAGES.find((p) => p.id === id) ?? null;
