import Button from '@/components/common/Button/Button';
import PageHero from '@/components/site/PageHero/PageHero';
import { COMPANY, FAQ } from '@/config/company';
import { ROUTES } from '@/config/constants';
import { SEO_PAGES } from '@/config/seo';
import useSeo from '@/hooks/useSeo';

import styles from './Faq.module.scss';

export default function Faq() {
  useSeo(SEO_PAGES[ROUTES.FAQ]);

  return (
    <>
      <PageHero
        title="Frequently Asked Questions"
        crumb="FAQ"
        text={`About ${COMPANY.name}, its products and its business plan.`}
      />
      <section className={styles.section}>
        {FAQ.map(({ question, answer }) => (
          <article key={question} className={styles.item}>
            <h2>{question}</h2>
            <p>{answer}</p>
          </article>
        ))}
        <div className={styles.actions}>
          <Button to={ROUTES.CONTACT}>Ask us a question</Button>
          <Button to={ROUTES.PRODUCTS} variant="outline">
            View products
          </Button>
        </div>
      </section>
    </>
  );
}
