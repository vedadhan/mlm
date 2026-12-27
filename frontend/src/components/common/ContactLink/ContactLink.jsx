import { useState } from 'react';

import { companyEmail, companyPhone } from '@/utils/contact';

import styles from './ContactLink.module.scss';

const KINDS = {
  email: { label: 'Show email', value: companyEmail, href: (email) => `mailto:${email}` },
  phone: {
    label: 'Show phone number',
    value: companyPhone,
    href: (phone) => `tel:${phone.replaceAll(' ', '')}`,
  },
};

// The company's email or phone, put on the page only after a click, so that bots collecting addresses find nothing
export default function ContactLink({ kind }) {
  const [shown, setShown] = useState(false);
  const { label, value, href } = KINDS[kind];

  if (!shown) {
    return (
      <button type="button" className={styles.show} onClick={() => setShown(true)}>
        {label}
      </button>
    );
  }
  return <a href={href(value())}>{value()}</a>;
}
