import { ArrowRight, FileCheck2, Scale } from 'lucide-react';

import Button from '@/components/common/Button/Button';
import Icon from '@/components/common/Icon/Icon';
import PageHero from '@/components/site/PageHero/PageHero';
import RankCard from '@/components/site/RankCard/RankCard';
import SectionHeading from '@/components/site/SectionHeading/SectionHeading';
import { ROUTES } from '@/config/constants';
import { SEO_PAGES } from '@/config/seo';
import useSeo from '@/hooks/useSeo';
import { BUSINESS_PLAN_TEXT, INCENTIVE_TYPES, KYC_DOCUMENTS, RETAIL_PROFIT } from '@/config/company';
import usePlan from '@/hooks/usePlan';
import { formatCurrency } from '@/utils/format';

import styles from './BusinessPlan.module.scss';

const { mrp, dp } = RETAIL_PROFIT.example;

export default function BusinessPlan() {
  useSeo(SEO_PAGES[ROUTES.BUSINESS_PLAN]);
  const { ranks } = usePlan();

  return (
    <>
      <PageHero
        title="Ayuvexa Lifecare Business Plan"
        crumb="Business Plan"
        text="Set up your own business distributing products — incentives are paid on the sales of products."
      />

      <section className={styles.section}>
        <div className={styles.intro}>
          {BUSINESS_PLAN_TEXT.map((text) => (
            <p key={text}>{text}</p>
          ))}
        </div>
      </section>

      {/* ---------- Incentives ---------- */}
      <section className={styles.sectionAlt}>
        <div className={styles.container}>
          <SectionHeading eyebrow="Compensation" title="Types of incentives & rewards" />
          <ol className={styles.incentives}>
            {INCENTIVE_TYPES.map((type, index) => (
              <li key={type.id}>
                <span className={styles.no}>{index + 1}</span>
                <Icon name={type.icon} size={22} />
                <div>
                  <strong>{type.name}</strong>
                  <span>{type.short}</span>
                </div>
              </li>
            ))}
          </ol>
        </div>
      </section>

      {/* ---------- Retail profit ---------- */}
      <section className={styles.section}>
        <div className={styles.split}>
          <div>
            <SectionHeading
              eyebrow="Income 1"
              title={`Retail profit (${RETAIL_PROFIT.min}% to ${RETAIL_PROFIT.max}%)`}
              align="left"
            />
            <p className={styles.paragraph}>{RETAIL_PROFIT.text}</p>
            <p className={styles.paragraph}>
              Independent Distributors in Ayuvexa Lifecare can earn retail profit of up to {RETAIL_PROFIT.max}
              % on the MRP of the products.
            </p>
          </div>
          <div className={styles.example}>
            <span className={styles.exampleTag}>Example</span>
            <p>
              A product with MRP {formatCurrency(mrp)} is bought by a distributor at DP {formatCurrency(dp)}{' '}
              and resold at MRP.
            </p>
            <dl>
              <div>
                <dt>MRP</dt>
                <dd>{formatCurrency(mrp)}</dd>
              </div>
              <div>
                <dt>DP</dt>
                <dd>− {formatCurrency(dp)}</dd>
              </div>
              <div className={styles.total}>
                <dt>Retail profit</dt>
                <dd>
                  {formatCurrency(mrp - dp)} <small>({Math.round(((mrp - dp) / mrp) * 100)}%)</small>
                </dd>
              </div>
            </dl>
          </div>
        </div>
      </section>

      {/* ---------- Binary matching ---------- */}
      <section className={styles.sectionDark}>
        <div className={styles.split}>
          <div>
            <SectionHeading eyebrow="Income 2" title="Weekly matching bonus" align="left" light />
            <p className={styles.lightText}>
              Your team grows in two groups — a <strong>Left group</strong> and a <strong>Right group</strong>
              . Every week the Business Volume (BV) from product purchases in both groups is matched. You are
              paid on the matched BV; the unmatched balance of the stronger side is carried forward to the
              next week.
            </p>
          </div>
          <div
            className={styles.binary}
            aria-label="Matching example: 1,200 BV left and 800 BV right gives 800 BV matched and 400 BV carried forward"
          >
            <div className={styles.binaryYou}>You</div>
            <div className={styles.binaryLegs}>
              <div>
                <span>Left group</span>
                <strong>1,200 BV</strong>
              </div>
              <div>
                <span>Right group</span>
                <strong>800 BV</strong>
              </div>
            </div>
            <div className={styles.binaryResult}>
              <Scale size={18} aria-hidden="true" />
              <span>
                <strong>800 BV</strong> matched · <strong>400 BV</strong> left carry forward
              </span>
            </div>
          </div>
        </div>
      </section>

      {/* ---------- Ranks ---------- */}
      <section className={styles.sectionAlt}>
        <div className={styles.container}>
          <SectionHeading
            eyebrow="Incomes 3, 4 & 6"
            title="Rank achievement, growth bonus & monthly growth bonus"
            text="Meet the promotion criteria to earn the rank, its one-time growth bonus and gift. Meet the maintenance criteria each month to earn the monthly growth bonus."
          />
          <div className={styles.ranks}>
            {ranks.map((rank) => (
              <RankCard key={rank.level} rank={rank} />
            ))}
          </div>
        </div>
      </section>

      {/* ---------- KYC ---------- */}
      <section className={styles.section}>
        <div className={styles.container}>
          <SectionHeading
            eyebrow="Registration & KYC"
            title="Free registration"
            text="Registration costs nothing. Complete KYC to receive incentives."
          />
          <div className={styles.kyc}>
            {KYC_DOCUMENTS.map((doc) => (
              <div key={doc.id}>
                <FileCheck2 size={26} aria-hidden="true" />
                <strong>{doc.name}</strong>
                <span>{doc.purpose}</span>
              </div>
            ))}
          </div>
          <div className={styles.center}>
            <Button to={ROUTES.REGISTER} size="lg" icon={ArrowRight}>
              Register free
            </Button>
          </div>
          <p className={styles.disclaimer}>
            Incentives depend entirely on product sales made by you and your team. No income is guaranteed and
            there is no income for merely enrolling members. Plan details are subject to the company&apos;s
            terms & conditions.
          </p>
        </div>
      </section>
    </>
  );
}
