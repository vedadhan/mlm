import { Copy, MessageCircle, Share2 } from 'lucide-react';

import Button from '@/components/common/Button/Button';
import Card from '@/components/common/Card/Card';
import { ROUTES } from '@/config/constants';
import useAuth from '@/hooks/useAuth';
import useToast from '@/hooks/useToast';
import { COMPANY } from '@/mocks/company';

import styles from './Referral.module.scss';

export default function Referral() {
  const { user } = useAuth();
  const toast = useToast();
  const base = `${window.location.origin}${ROUTES.REGISTER}?sponsor=${user.id}`;
  const links = [
    { side: 'Left', url: `${base}&position=left` },
    { side: 'Right', url: `${base}&position=right` },
  ];
  const message = (url) =>
    `Join ${COMPANY.legalName} — Ayurvedic wellness products & a rewarding business opportunity. Register free: ${url}`;

  const copy = async (url) => {
    try {
      await navigator.clipboard.writeText(url);
      toast.success('Referral link copied');
    } catch {
      toast.error('Could not copy — please copy the link manually');
    }
  };

  const share = async (url) => {
    if (navigator.share) {
      await navigator.share({ title: COMPANY.legalName, text: message(url), url }).catch(() => {});
    } else {
      copy(url);
    }
  };

  return (
    <>
      <Card
        title="Your referral links"
        subtitle={`Anyone who applies with these links is placed under ${user.id}, on the chosen side, once the admin approves their join request.`}
      >
        <div className={styles.links}>
          {links.map(({ side, url }) => (
            <div key={side} className={styles.link}>
              <span className={styles.side}>{side} side</span>
              <code className={styles.url}>{url}</code>
              <div className={styles.actions}>
                <Button size="sm" icon={Copy} onClick={() => copy(url)}>
                  Copy
                </Button>
                <Button
                  size="sm"
                  variant="outline"
                  icon={MessageCircle}
                  to={`https://wa.me/?text=${encodeURIComponent(message(url))}`}
                  target="_blank"
                  rel="noreferrer"
                >
                  WhatsApp
                </Button>
                <Button size="sm" variant="ghost" icon={Share2} onClick={() => share(url)}>
                  Share
                </Button>
              </div>
            </div>
          ))}
        </div>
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
