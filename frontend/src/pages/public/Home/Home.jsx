import {
  ArrowRight,
  BadgePercent,
  FileCheck2,
  Gift,
  Layers,
  ShoppingBag,
  UserPlus,
  UsersRound,
} from 'lucide-react';
import { Link } from 'react-router';

import Button from '@/components/common/Button/Button';
import Icon from '@/components/common/Icon/Icon';
import Loader from '@/components/common/Loader/Loader';
import ProductCard from '@/components/product/ProductCard/ProductCard';
import SectionHeading from '@/components/site/SectionHeading/SectionHeading';
import { ROUTES, toPath } from '@/config/constants';
import { SEO_PAGES } from '@/config/seo';
import useSeo from '@/hooks/useSeo';
import { ABOUT_TEXT, COMPANY, INCENTIVE_TYPES, KYC_DOCUMENTS } from '@/config/company';
import usePlan from '@/hooks/usePlan';
import { formatIndianShort } from '@/utils/format';
import { queryState, useGetProductsQuery } from '@/store/api';

import styles from './Home.module.scss';

const STATS = [
  { value: '6', label: 'Product categories' },
  { value: '15', label: 'Rank levels' },
  { value: '40%', label: 'Retail profit (max)' },
  { value: '₹0', label: 'Registration fee' },
];

const STEPS = [
  { icon: UserPlus, title: 'Register free', text: 'Fill a simple registration form — no joining fee.' },
  { icon: FileCheck2, title: 'Complete KYC', text: 'Upload Aadhaar, PAN and bank passbook for payouts.' },
  {
    icon: ShoppingBag,
    title: 'Use & share products',
    text: 'Buy at Distributor Price and earn up to 40% retail.',
  },
  { icon: UsersRound, title: 'Build your team', text: 'Grow left & right groups and earn weekly matching.' },
];

export default function Home() {
  useSeo(SEO_PAGES[ROUTES.HOME]);
  const { categories, ranks } = usePlan();
  const { data: bestSellers, loading } = queryState(useGetProductsQuery({ bestSeller: true }));

  return (
    <>
      {/* ---------- Hero ---------- */}
      <section className={styles.hero}>
        <div className={styles.heroInner}>
          <div className={styles.heroText}>
            <span className={styles.heroEyebrow}>{COMPANY.name}</span>
            <h1>
              Ayurvedic wellness, <em>rewarding</em> opportunity.
            </h1>
            <p>
              {COMPANY.legalName} brings nature-powered health, skin, hair, oral, agriculture and home care
              products — and a business plan built to help you grow. {COMPANY.tagline}.
            </p>
            <div className={styles.heroActions}>
              <Button to={ROUTES.REGISTER} size="lg" variant="light" icon={UserPlus}>
                Join free today
              </Button>
              <Link to={ROUTES.BUSINESS_PLAN} className={styles.heroLink}>
                View business plan <ArrowRight size={16} aria-hidden="true" />
              </Link>
            </div>
          </div>
          <div className={styles.heroArt} aria-hidden="true">
            <div className={styles.heroLogo}>
              <img src={COMPANY.logo} alt="" />
            </div>
            <span className={styles.chip} data-pos="1">
              <BadgePercent size={16} /> Up to 40% retail profit
            </span>
            <span className={styles.chip} data-pos="2">
              <Layers size={16} /> 15 rank levels
            </span>
            <span className={styles.chip} data-pos="3">
              <Gift size={16} /> Gifts & international trips
            </span>
          </div>
        </div>
        <div className={styles.stats}>
          {STATS.map((stat) => (
            <div key={stat.label}>
              <strong>{stat.value}</strong>
              <span>{stat.label}</span>
            </div>
          ))}
        </div>
      </section>

      {/* ---------- About ---------- */}
      <section className={styles.section}>
        <div className={styles.about}>
          <div>
            <SectionHeading eyebrow="Welcome" title="Innovating care for a better tomorrow" align="left" />
            {ABOUT_TEXT.map((text) => (
              <p key={text} className={styles.paragraph}>
                {text}
              </p>
            ))}
            <Button to={ROUTES.ABOUT} variant="outline" className={styles.aboutButton}>
              More about us
            </Button>
          </div>
          <div className={styles.founder}>
            <span className={styles.founderBadge}>New beginning</span>
            <div className={styles.founderAvatar}>AV</div>
            <strong>{COMPANY.founder.name}</strong>
            <span>{COMPANY.founder.title}</span>
            <p>
              {COMPANY.legalName} — {COMPANY.tagline}
            </p>
          </div>
        </div>
      </section>

      {/* ---------- Categories ---------- */}
      <section className={styles.sectionAlt}>
        <div className={styles.container}>
          <SectionHeading
            eyebrow="Our products"
            title="We categorized our products in six sections"
            text="Every product carries a Distributor Price (DP) and Business Volume (BV) that count towards your rank."
          />
          <div className={styles.categories}>
            {categories.map((category) => (
              <Link
                key={category.id}
                to={`${ROUTES.PRODUCTS}?category=${category.id}`}
                className={styles.category}
                style={{ '--tone': category.tone }}
              >
                <span className={styles.hex}>
                  <Icon name={category.icon} size={30} />
                </span>
                <strong>{category.name}</strong>
              </Link>
            ))}
          </div>
        </div>
      </section>

      {/* ---------- Best sellers ---------- */}
      <section className={styles.section}>
        <div className={styles.container}>
          <SectionHeading eyebrow="Best sellers" title="Loved by our members" />
          {loading ? (
            <Loader />
          ) : (
            <div className={styles.products}>
              {bestSellers.slice(0, 4).map((product) => (
                <ProductCard
                  key={product.id}
                  product={product}
                  to={toPath(ROUTES.PRODUCT_DETAIL, { productId: product.id })}
                />
              ))}
            </div>
          )}
          <div className={styles.center}>
            <Button to={ROUTES.PRODUCTS} variant="outline" icon={ShoppingBag}>
              View all products
            </Button>
          </div>
        </div>
      </section>

      {/* ---------- How it works ---------- */}
      <section className={styles.sectionDark}>
        <div className={styles.container}>
          <SectionHeading eyebrow="How it works" title="Start your business in four steps" light />
          <ol className={styles.steps}>
            {STEPS.map((step, index) => (
              <li key={step.title}>
                <span className={styles.stepNo}>{String(index + 1).padStart(2, '0')}</span>
                <step.icon size={28} aria-hidden="true" />
                <strong>{step.title}</strong>
                <p>{step.text}</p>
              </li>
            ))}
          </ol>
        </div>
      </section>

      {/* ---------- Incentives ---------- */}
      <section className={styles.section}>
        <div className={styles.container}>
          <SectionHeading
            eyebrow="Earn while you grow"
            title="Types of incentives & rewards"
            text="Incentives are paid on the sales of products — never on joining."
          />
          <div className={styles.incentives}>
            {INCENTIVE_TYPES.map((type, index) => (
              <div key={type.id} className={styles.incentive}>
                <span className={styles.incentiveNo}>{index + 1}</span>
                <Icon name={type.icon} size={26} />
                <strong>{type.name}</strong>
                <span>{type.short}</span>
              </div>
            ))}
          </div>
        </div>
      </section>

      {/* ---------- Rank ladder preview ---------- */}
      <section className={styles.sectionAlt}>
        <div className={styles.container}>
          <SectionHeading
            eyebrow="Rank achievement"
            title="Climb 15 levels — from AYU-Spark to AYU-Agni"
            text="Every rank brings a one-time growth bonus, a monthly growth bonus on maintenance, and a gift."
          />
          <div className={styles.ladder}>
            {ranks.map((rank) => (
              <div key={rank.level} className={styles.rung}>
                <span>L{rank.level}</span>
                <strong>{rank.name}</strong>
                <small>₹{formatIndianShort(rank.growthBonus)} bonus</small>
                <em>{rank.gift}</em>
              </div>
            ))}
          </div>
          <div className={styles.center}>
            <Button to={ROUTES.BUSINESS_PLAN}>See full rank criteria</Button>
          </div>
        </div>
      </section>

      {/* ---------- KYC + CTA ---------- */}
      <section className={styles.section}>
        <div className={styles.cta}>
          <div>
            <span className={styles.free}>Free registration</span>
            <h2>Ready to begin your Ayuvexa journey?</h2>
            <p>Keep these KYC documents handy:</p>
            <ul>
              {KYC_DOCUMENTS.map((doc) => (
                <li key={doc.id}>
                  <FileCheck2 size={16} aria-hidden="true" />
                  {doc.name} <span>— {doc.purpose}</span>
                </li>
              ))}
            </ul>
          </div>
          <div className={styles.ctaActions}>
            <Button to={ROUTES.REGISTER} size="lg" variant="light">
              Create account
            </Button>
            <Button to={ROUTES.LOGIN} size="lg" variant="outline" className={styles.ctaOutline}>
              Member login
            </Button>
          </div>
        </div>
      </section>
    </>
  );
}
