// What search engines are told about each public page. Used in the browser by hooks/useSeo and at build time by
// seoPlugin.js, which is why the imports are relative.
import { COMPANY } from './company.js';
import { ROUTES } from './constants.js';

export const SITE_URL = COMPANY.websiteUrl;

const page = (path, title, description) => [path, Object.freeze({ path, title, description })];

// Every page listed here is indexed and is in the sitemap. Every other page is kept out of search results.
export const SEO_PAGES = Object.freeze(
  Object.fromEntries([
    page(
      ROUTES.HOME,
      `${COMPANY.legalName} | Ayurvedic Wellness Products`,
      `The official website of ${COMPANY.legalName} — Ayurvedic health, skin, hair, oral, agriculture and home care products, and a direct selling business opportunity.`,
    ),
    page(
      ROUTES.ABOUT,
      `About Us | ${COMPANY.name}`,
      `Get to know ${COMPANY.legalName}, an Ayurvedic wellness and direct selling company that takes care of product quality, prices and customers.`,
    ),
    page(
      ROUTES.MISSION,
      `Our Mission | ${COMPANY.name}`,
      `The mission of ${COMPANY.name}: a business opportunity in Ayurvedic wellness for every associate.`,
    ),
    page(
      ROUTES.VISION,
      `Our Vision | ${COMPANY.name}`,
      `The vision of ${COMPANY.name}: awareness of the direct selling industry for everyone connected with it.`,
    ),
    page(
      ROUTES.PRODUCTS,
      `Ayurvedic Products | ${COMPANY.name}`,
      `Browse ${COMPANY.name} products: Ayurvedic health, skin, hair, oral, agriculture and home care.`,
    ),
    page(
      ROUTES.BUSINESS_PLAN,
      `Business Plan | ${COMPANY.name}`,
      `How the ${COMPANY.name} business plan works: retail profit, incentives on product sales, ranks and rewards.`,
    ),
    page(
      ROUTES.FAQ,
      `Frequently Asked Questions | ${COMPANY.name}`,
      `Answers about ${COMPANY.name}: what it sells, how to join, what registration costs and how incentives are paid.`,
    ),
    page(
      ROUTES.CONTACT,
      `Contact Us | ${COMPANY.name}`,
      `Contact ${COMPANY.legalName} with questions about products, the business plan or your account.`,
    ),
    page(
      ROUTES.LOGIN,
      `Member Login | ${COMPANY.name}`,
      `Sign in to your ${COMPANY.name} member account to order products and see your team, income and wallet.`,
    ),
    page(
      ROUTES.REGISTER,
      `Join Ayuvexa | ${COMPANY.name}`,
      `Register free with ${COMPANY.name} as a customer or Independent Distributor.`,
    ),
  ]),
);

// Tells Google the company's names, logo and official website. Add the phone number, the address and the social
// media profiles (sameAs) once COMPANY has the real ones: wrong details here do harm.
export const STRUCTURED_DATA = Object.freeze({
  '@context': 'https://schema.org',
  '@graph': [
    {
      '@type': 'Organization',
      '@id': `${SITE_URL}/#organization`,
      name: COMPANY.name,
      legalName: COMPANY.legalName,
      alternateName: ['Ayuvexa', 'Ayuvexa Lifecare Private Limited'],
      url: `${SITE_URL}/`,
      logo: `${SITE_URL}${COMPANY.logo}`,
      slogan: COMPANY.tagline,
      contactPoint: {
        '@type': 'ContactPoint',
        contactType: 'customer support',
        url: `${SITE_URL}${ROUTES.CONTACT}`,
      },
    },
    {
      '@type': 'WebSite',
      '@id': `${SITE_URL}/#website`,
      name: COMPANY.name,
      alternateName: ['Ayuvexa', COMPANY.legalName],
      url: `${SITE_URL}/`,
      publisher: { '@id': `${SITE_URL}/#organization` },
    },
  ],
});
