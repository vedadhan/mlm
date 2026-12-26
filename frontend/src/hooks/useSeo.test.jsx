import { renderHook } from '@testing-library/react';

import { SEO_PAGES } from '@/config/seo';
import { ROUTES } from '@/config/constants';
import useDocumentTitle from '@/hooks/useDocumentTitle';
import useSeo from '@/hooks/useSeo';

const attribute = (selector, name) => document.head.querySelector(selector)?.getAttribute(name);
const robots = () => attribute('meta[name="robots"]', 'content');
const canonical = () => attribute('link[rel="canonical"]', 'href');

describe('useSeo', () => {
  it('describes a public page and lets it be indexed', () => {
    renderHook(() => useSeo(SEO_PAGES[ROUTES.ABOUT]));
    expect(document.title).toBe('About Us | Ayuvexa Lifecare');
    expect(attribute('meta[name="description"]', 'content')).toContain('Ayuvexa Lifecare Pvt. Ltd.');
    expect(canonical()).toBe('https://www.ayuvexa.com/about');
    expect(robots()).toBeUndefined();
  });

  it('hides a private page, and shows the next public page again', () => {
    renderHook(() => useDocumentTitle('Dashboard'));
    expect(robots()).toBe('noindex');
    expect(canonical()).toBeUndefined();
    renderHook(() => useSeo(SEO_PAGES[ROUTES.HOME]));
    expect(robots()).toBeUndefined();
    expect(canonical()).toBe('https://www.ayuvexa.com/');
  });
});
