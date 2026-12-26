import { Copy, MessageCircle, Share2 } from 'lucide-react';

import Button from '@/components/common/Button/Button';
import { ROUTES } from '@/config/constants';
import useToast from '@/hooks/useToast';
import { COMPANY } from '@/config/company';

import styles from './ReferralLinks.module.scss';

// Left / right join links for a sponsor, with copy, WhatsApp and native share
export default function ReferralLinks({ sponsorId }) {
  const toast = useToast();
  const base = `${window.location.origin}${ROUTES.REGISTER}?sponsor=${sponsorId}`;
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
    <div className={styles.links}>
      {links.map(({ side, url }) => (
        <div key={side} className={styles.link}>
          <span className={styles.side}>{side} side</span>
          <code className={styles.url}>{url}</code>
          <div className={styles.actions}>
            <Button size="sm" icon={Copy} onClick={() => copy(url)}>
              Copy {side.toLowerCase()} link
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
  );
}
