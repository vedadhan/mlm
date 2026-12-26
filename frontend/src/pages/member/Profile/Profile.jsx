import { Pencil } from 'lucide-react';
import { Link } from 'react-router';

import Avatar from '@/components/common/Avatar/Avatar';
import Badge, { StatusBadge } from '@/components/common/Badge/Badge';
import Button from '@/components/common/Button/Button';
import Card from '@/components/common/Card/Card';
import Loader from '@/components/common/Loader/Loader';
import { ROUTES } from '@/config/constants';
import useAuth from '@/hooks/useAuth';
import { KYC_DOCUMENTS } from '@/config/company';
import usePlan from '@/hooks/usePlan';
import { formatDate } from '@/utils/format';
import { queryState, useGetProfileQuery } from '@/store/api';

import styles from './Profile.module.scss';

const mask = (value) => (value ? `${'•'.repeat(Math.max(0, value.length - 4))}${value.slice(-4)}` : '—');

function DetailList({ items }) {
  return (
    <dl className={styles.details}>
      {items.map(([label, value]) => (
        <div key={label}>
          <dt>{label}</dt>
          <dd>{value || '—'}</dd>
        </div>
      ))}
    </dl>
  );
}

export default function Profile() {
  const { user } = useAuth();
  const { rankName } = usePlan();
  const { data: member, loading } = queryState(useGetProfileQuery(user.id));

  if (loading) return <Loader />;
  const rank = rankName(member.rankLevel);

  return (
    <>
      <section className={styles.hero}>
        <Avatar name={member.name} size={80} />
        <div className={styles.heroText}>
          <h2>{member.name}</h2>
          <span>
            {member.id} · Joined {formatDate(member.joinedAt)}
          </span>
          <div className={styles.badges}>
            <StatusBadge status={member.status} />
            <Badge tone="brand">{rank ?? 'Unranked'}</Badge>
          </div>
        </div>
        <Button to={ROUTES.MEMBER_EDIT_PROFILE} icon={Pencil} variant="outline">
          Edit profile
        </Button>
      </section>

      <div className="grid-2">
        <Card title="Personal details">
          <DetailList
            items={[
              ['Full name', member.name],
              ['Email', member.email],
              ['Mobile', member.mobile],
              ['Date of birth', formatDate(member.dob)],
              ['Gender', member.gender],
              [
                'Address',
                [member.address, member.city, member.state, member.pincode].filter(Boolean).join(', '),
              ],
            ]}
          />
        </Card>
        <Card title="Network details">
          <DetailList
            items={[
              ['Sponsor ID', member.sponsorId],
              ['Sponsor name', member.sponsorName],
              [
                'Placement',
                member.position === 'left' ? 'Left' : member.position === 'right' ? 'Right' : '—',
              ],
              ['Activation date', formatDate(member.activatedAt)],
              ['Current rank', rank ?? 'Unranked'],
              ['Nominee', member.nominee?.name ? `${member.nominee.name} (${member.nominee.relation})` : ''],
            ]}
          />
        </Card>
        <Card title="Bank details">
          <DetailList
            items={[
              ['Account holder', member.bank?.accountName],
              ['Account number', mask(member.bank?.accountNumber)],
              ['IFSC', member.bank?.ifsc],
              ['Bank', member.bank?.bankName],
              ['Branch', member.bank?.branch],
              ['PAN', mask(member.pan)],
            ]}
          />
        </Card>
        <Card title="KYC status" actions={<Link to={ROUTES.MEMBER_KYC}>Update KYC</Link>}>
          <ul className={styles.kyc}>
            {KYC_DOCUMENTS.map((doc) => (
              <li key={doc.id}>
                <div>
                  <strong>{doc.name}</strong>
                  <span>{doc.purpose}</span>
                </div>
                <StatusBadge status={member.kyc?.[doc.id]?.status ?? 'not_uploaded'} />
              </li>
            ))}
          </ul>
        </Card>
      </div>
    </>
  );
}
