import { Eye, HeartHandshake, Leaf, ShieldCheck, Target, Users } from 'lucide-react';
import { NavLink } from 'react-router';

import Button from '@/components/common/Button/Button';
import ContactLink from '@/components/common/ContactLink/ContactLink';
import PageHero from '@/components/site/PageHero/PageHero';
import { ROUTES } from '@/config/constants';
import { SEO_PAGES } from '@/config/seo';
import useSeo from '@/hooks/useSeo';
import useRouteHandle from '@/hooks/useRouteHandle';
import { ABOUT_TEXT, COMPANY, MISSION_TEXT, VISION_TEXT } from '@/config/company';
import cx from '@/utils/cx';

import styles from './About.module.scss';

const SECTIONS = {
  about: {
    route: ROUTES.ABOUT,
    title: 'About Ayuvexa Lifecare',
    icon: Users,
    heading: 'Innovating care for a better tomorrow',
    body: ABOUT_TEXT,
  },
  mission: {
    route: ROUTES.MISSION,
    title: 'Our Mission',
    icon: Target,
    heading: 'Financial freedom through Ayurvedic wellness',
    body: [MISSION_TEXT],
  },
  vision: {
    route: ROUTES.VISION,
    title: 'Our Vision',
    icon: Eye,
    heading: 'Awareness of direct selling for every person',
    body: [VISION_TEXT],
  },
};

const VALUES = [
  {
    icon: Leaf,
    title: 'Natural ingredients',
    text: 'Ayurveda-inspired formulations across six care categories.',
  },
  {
    icon: ShieldCheck,
    title: 'Quality & fair prices',
    text: 'Adequate care of product quality, prices and customers.',
  },
  {
    icon: HeartHandshake,
    title: 'People first',
    text: 'Training and support for every Independent Distributor.',
  },
];

export default function About() {
  const { section = 'about' } = useRouteHandle();
  const content = SECTIONS[section];
  useSeo(SEO_PAGES[content.route]);

  return (
    <>
      <PageHero title={content.title} text={COMPANY.tagline} />
      <section className={styles.section}>
        <nav className={styles.tabs} aria-label="About sections">
          <NavLink to={ROUTES.ABOUT} className={({ isActive }) => cx(styles.tab, isActive && styles.active)}>
            About Company
          </NavLink>
          <NavLink
            to={ROUTES.MISSION}
            className={({ isActive }) => cx(styles.tab, isActive && styles.active)}
          >
            Our Mission
          </NavLink>
          <NavLink to={ROUTES.VISION} className={({ isActive }) => cx(styles.tab, isActive && styles.active)}>
            Our Vision
          </NavLink>
        </nav>

        <div className={styles.content}>
          <div className={styles.text}>
            <span className={styles.icon}>
              <content.icon size={28} aria-hidden="true" />
            </span>
            <h2>{content.heading}</h2>
            {content.body.map((paragraph) => (
              <p key={paragraph}>{paragraph}</p>
            ))}
            <div className={styles.actions}>
              <Button to={ROUTES.REGISTER}>Join free</Button>
              <Button to={ROUTES.BUSINESS_PLAN} variant="outline">
                Business plan
              </Button>
            </div>
          </div>
          <aside className={styles.card}>
            <img src={COMPANY.logo} alt="" className={styles.logo} />
            <strong>{COMPANY.legalName}</strong>
            <span>{COMPANY.motto}</span>
            <dl>
              <div>
                <dt>Co-Founder & CEO</dt>
                <dd>{COMPANY.founder.name}</dd>
              </div>
              <div>
                <dt>Email</dt>
                <dd>
                  <ContactLink kind="email" />
                </dd>
              </div>
              <div>
                <dt>Website</dt>
                <dd>{COMPANY.website}</dd>
              </div>
            </dl>
          </aside>
        </div>

        <div className={styles.values}>
          {VALUES.map((value) => (
            <div key={value.title}>
              <value.icon size={26} aria-hidden="true" />
              <strong>{value.title}</strong>
              <p>{value.text}</p>
            </div>
          ))}
        </div>
      </section>
    </>
  );
}
