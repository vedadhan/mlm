import { Globe, Mail, MapPin, Phone, Send } from 'lucide-react';
import { useState } from 'react';

import BotTrap from '@/components/common/BotTrap/BotTrap';
import Button from '@/components/common/Button/Button';
import ContactLink from '@/components/common/ContactLink/ContactLink';
import { FormGrid, TextAreaField, TextField } from '@/components/common/Form/Form';
import PageHero from '@/components/site/PageHero/PageHero';
import useAsyncAction from '@/hooks/useAsyncAction';
import useBotTrap, { BOT_MESSAGE } from '@/hooks/useBotTrap';
import { ROUTES } from '@/config/constants';
import { SEO_PAGES } from '@/config/seo';
import useSeo from '@/hooks/useSeo';
import { COMPANY } from '@/config/company';
import { isEmail, isMobile, validate } from '@/utils/validation';
import { useSendEnquiryMutation } from '@/store/api';

import styles from './Contact.module.scss';

const EMPTY = { name: '', email: '', mobile: '', subject: '', message: '' };
const RULES = {
  name: (v) => (!v.trim() ? 'Enter your name' : ''),
  email: (v) => (!isEmail(v) ? 'Enter a valid email' : ''),
  mobile: (v) => (v && !isMobile(v) ? 'Enter a valid mobile number' : ''),
  message: (v) => (v.trim().length < 10 ? 'Message should be at least 10 characters' : ''),
};

const CONTACTS = [
  { icon: Mail, label: 'Email us', kind: 'email' },
  { icon: Globe, label: 'Website', value: COMPANY.website, href: COMPANY.websiteUrl },
  { icon: Phone, label: 'Call us', kind: 'phone' },
  { icon: MapPin, label: 'Office', value: COMPANY.address },
];

export default function Contact() {
  useSeo(SEO_PAGES[ROUTES.CONTACT]);
  const [form, setForm] = useState(EMPTY);
  const [errors, setErrors] = useState({});
  const { run, pending } = useAsyncAction();
  const { trapRef, isBot } = useBotTrap();
  const [sendEnquiry] = useSendEnquiryMutation();

  const update = (field) => (e) => {
    setForm((f) => ({ ...f, [field]: e.target.value }));
    setErrors((er) => ({ ...er, [field]: undefined }));
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    const found = validate(form, RULES);
    setErrors(found);
    if (Object.keys(found).length) return;
    if (isBot()) {
      setErrors({ message: BOT_MESSAGE });
      return;
    }
    const ok = await run(
      () => sendEnquiry(form).unwrap(),
      'Thank you! Our team will get back to you shortly.',
    );
    if (ok) setForm(EMPTY);
  };

  return (
    <>
      <PageHero
        title="Contact Us"
        text="Questions about products, the business plan or your account? We're here to help."
      />
      <section className={styles.section}>
        <div className={styles.cards}>
          {CONTACTS.map((item) => (
            <div key={item.label} className={styles.card}>
              <span className={styles.icon}>
                <item.icon size={22} aria-hidden="true" />
              </span>
              <span className={styles.label}>{item.label}</span>
              {item.kind && <ContactLink kind={item.kind} />}
              {item.href && (
                <a
                  href={item.href}
                  target={item.href.startsWith('http') ? '_blank' : undefined}
                  rel="noreferrer"
                >
                  {item.value}
                </a>
              )}
              {!item.kind && !item.href && <span>{item.value}</span>}
            </div>
          ))}
        </div>

        <form className={styles.form} onSubmit={handleSubmit} noValidate>
          <h2>Send us a message</h2>
          <BotTrap ref={trapRef} />
          <FormGrid columns={2}>
            <TextField
              label="Your name"
              value={form.name}
              onChange={update('name')}
              error={errors.name}
              required
            />
            <TextField
              label="Email"
              type="email"
              value={form.email}
              onChange={update('email')}
              error={errors.email}
              required
            />
            <TextField
              label="Mobile"
              inputMode="numeric"
              maxLength={10}
              value={form.mobile}
              onChange={update('mobile')}
              error={errors.mobile}
            />
            <TextField label="Subject" value={form.subject} onChange={update('subject')} />
          </FormGrid>
          <TextAreaField
            label="Message"
            value={form.message}
            onChange={update('message')}
            error={errors.message}
            className={styles.message}
            required
          />
          <Button type="submit" icon={Send} loading={pending} className={styles.submit}>
            Send message
          </Button>
        </form>
      </section>
    </>
  );
}
