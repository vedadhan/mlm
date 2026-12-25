import Card from '@/components/common/Card/Card';
import ReferralLinks from '@/components/team/ReferralLinks/ReferralLinks';
import useAuth from '@/hooks/useAuth';

import styles from './Referral.module.scss';

export default function Referral() {
  const { user } = useAuth();

  return (
    <>
      <Card
        title="Your referral links"
        subtitle={`Anyone who applies with these links is placed under ${user.id}, on the chosen side, once the admin approves their join request.`}
      >
        <ReferralLinks sponsorId={user.id} />
      </Card>
      <Card title="Tips for sharing">
        <ul className={styles.tips}>
          <li>Share the products first — let people experience the quality of Ayuvexa products.</li>
          <li>Balance your left and right teams; the weekly matching bonus is paid on matched BV.</li>
          <li>Help your new members complete KYC so their incentives aren&apos;t held up.</li>
        </ul>
      </Card>
    </>
  );
}
