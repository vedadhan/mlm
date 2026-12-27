import { Printer } from 'lucide-react';

import Button from '@/components/common/Button/Button';
import Loader from '@/components/common/Loader/Loader';
import Logo from '@/components/common/Logo/Logo';
import useAuth from '@/hooks/useAuth';
import { COMPANY } from '@/config/company';
import { formatDate } from '@/utils/format';
import { queryState, useGetProfileQuery } from '@/store/api';
import { companyEmail } from '@/utils/contact';

import styles from './WelcomeLetter.module.scss';

export default function WelcomeLetter() {
  const { user } = useAuth();
  const { data: member, loading } = queryState(useGetProfileQuery(user.id));

  if (loading) return <Loader />;

  return (
    <>
      <div className={styles.toolbar}>
        <Button icon={Printer} onClick={() => window.print()}>
          Print / Save as PDF
        </Button>
      </div>
      <article className={styles.letter}>
        <header className={styles.header}>
          <Logo size={72} />
          <div className={styles.company}>
            <span>{companyEmail()}</span>
            <span>{COMPANY.website}</span>
          </div>
        </header>

        <h2 className={styles.title}>Welcome Letter</h2>
        <p className={styles.date}>Date: {formatDate(member.joinedAt)}</p>

        <p>
          Dear <strong>{member.name}</strong>,
        </p>
        <p>
          Welcome to the <strong>{COMPANY.legalName}</strong> family! We are delighted to have you with us as
          an Independent Distributor. {COMPANY.tagline} — and you are now part of that journey.
        </p>

        <table className={styles.table}>
          <tbody>
            <tr>
              <th scope="row">Member ID</th>
              <td>{member.id}</td>
              <th scope="row">Joining date</th>
              <td>{formatDate(member.joinedAt)}</td>
            </tr>
            <tr>
              <th scope="row">Sponsor ID</th>
              <td>{member.sponsorId}</td>
              <th scope="row">Sponsor name</th>
              <td>{member.sponsorName}</td>
            </tr>
            <tr>
              <th scope="row">Mobile</th>
              <td>{member.mobile}</td>
              <th scope="row">Placement</th>
              <td>{member.position === 'left' ? 'Left' : 'Right'}</td>
            </tr>
          </tbody>
        </table>

        <p>
          Our overall business attitude is shaped by our value of care. We believe long-term success can only
          be achieved by taking adequate care of product quality, prices and our customers. Use our Ayurvedic
          products, share them with others, and build your team to earn incentives and rewards as per the
          company plan.
        </p>
        <p>
          Please complete your KYC (Aadhaar card, PAN card and bank passbook) from your member panel so that
          your incentives can be released without delay.
        </p>
        <p>We wish you great success, prosperity and happiness.</p>

        <footer className={styles.sign}>
          <span>Warm regards,</span>
          <strong>Management Team</strong>
          <span>{COMPANY.legalName}</span>
        </footer>
      </article>
    </>
  );
}
