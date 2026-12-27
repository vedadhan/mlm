import { Printer } from 'lucide-react';

import Avatar from '@/components/common/Avatar/Avatar';
import Button from '@/components/common/Button/Button';
import Loader from '@/components/common/Loader/Loader';
import Logo from '@/components/common/Logo/Logo';
import useAuth from '@/hooks/useAuth';
import { COMPANY } from '@/config/company';
import { formatDate } from '@/utils/format';
import { queryState, useGetProfileQuery } from '@/store/api';
import { companyPhone } from '@/utils/contact';

import styles from './IdCard.module.scss';

// Account → ID Card: printable distributor identity card (front and back)
export default function IdCard() {
  const { user } = useAuth();
  const { data: member, loading } = queryState(useGetProfileQuery(user.id));

  if (loading) return <Loader />;

  const details = [
    ['Joining date', formatDate(member.joinedAt)],
    ['Activation date', member.activatedAt ? formatDate(member.activatedAt) : 'Not active yet'],
    ['Date of birth', formatDate(member.dob)],
    ['Mobile', member.mobile],
    ['Email', member.email],
    ['City', [member.city, member.state].filter(Boolean).join(', ') || '—'],
  ];

  return (
    <>
      <div className={styles.toolbar}>
        <Button icon={Printer} onClick={() => window.print()}>
          Print / Save as PDF
        </Button>
      </div>

      <div className={styles.sheet}>
        <article className={styles.card} aria-label="ID card — front">
          <header className={styles.band}>
            <Logo size={40} light />
          </header>
          <div className={styles.identity}>
            <Avatar name={member.name} size={84} />
            <h2 className={styles.name}>{member.name}</h2>
            <span className={styles.role}>Independent Distributor</span>
            <strong className={styles.memberId}>{member.id}</strong>
            <span className={member.status === 'active' ? styles.active : styles.inactive}>
              {member.status === 'active' ? 'Active (paid)' : 'Inactive (unpaid)'}
            </span>
          </div>
        </article>

        <article className={styles.card} aria-label="ID card — back">
          <dl className={styles.details}>
            {details.map(([label, value]) => (
              <div key={label}>
                <dt>{label}</dt>
                <dd>{value}</dd>
              </div>
            ))}
          </dl>
          <footer className={styles.footer}>
            <strong>{COMPANY.legalName}</strong>
            <span>{COMPANY.address}</span>
            <span>
              {companyPhone()} · {COMPANY.website}
            </span>
            <span className={styles.note}>If found, please return to the address above.</span>
          </footer>
        </article>
      </div>
    </>
  );
}
