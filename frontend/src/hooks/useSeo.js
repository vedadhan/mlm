import { useEffect } from 'react';

import env from '@/config/env';
import { SITE_URL } from '@/config/seo';

// Updates the tag that `selector` finds, adds it if it is missing, or removes it if there is no value
function setTag(selector, tag, attributes, value) {
  let element = document.head.querySelector(selector);
  if (!value) {
    element?.remove();
    return;
  }
  if (!element) {
    element = document.createElement(tag);
    document.head.append(element);
  }
  Object.entries(attributes).forEach(([name, content]) => element.setAttribute(name, content));
}

// Title and search engine tags of the current page. A page without a `path` is kept out of search results.
export default function useSeo({ title, description, path }) {
  useEffect(() => {
    const url = path && `${SITE_URL}${path}`;
    const hidden = !path || env.appEnv === 'staging';
    document.title = title;
    setTag('meta[name="description"]', 'meta', { name: 'description', content: description }, description);
    setTag('meta[name="robots"]', 'meta', { name: 'robots', content: 'noindex' }, hidden);
    setTag('link[rel="canonical"]', 'link', { rel: 'canonical', href: url }, url);
  }, [title, description, path]);
}
