import { readFile, writeFile, mkdir } from 'node:fs/promises';
import path from 'node:path';

import { COMPANY } from './src/config/company.js';
import { SEO_PAGES, SITE_URL, STRUCTURED_DATA } from './src/config/seo.js';

const PLACEHOLDER = '<!-- seo -->';

const escapeHtml = (text) =>
  text.replaceAll('&', '&amp;').replaceAll('"', '&quot;').replaceAll('<', '&lt;').replaceAll('>', '&gt;');

function headTags({ path: route, title, description }, hidden) {
  const url = `${SITE_URL}${route}`;
  const tags = [
    `<meta name="description" content="${escapeHtml(description)}" />`,
    `<link rel="canonical" href="${url}" />`,
    `<meta property="og:type" content="website" />`,
    `<meta property="og:site_name" content="${escapeHtml(COMPANY.name)}" />`,
    `<meta property="og:title" content="${escapeHtml(title)}" />`,
    `<meta property="og:description" content="${escapeHtml(description)}" />`,
    `<meta property="og:url" content="${url}" />`,
    `<meta property="og:image" content="${SITE_URL}${COMPANY.logo}" />`,
    `<meta name="twitter:card" content="summary" />`,
  ];
  if (hidden) tags.push('<meta name="robots" content="noindex" />');
  if (route === '/') {
    const json = JSON.stringify(STRUCTURED_DATA).replaceAll('<', '\\u003c');
    tags.push(`<script type="application/ld+json">${json}</script>`);
  }
  return tags.join('\n    ');
}

// After the build, gives every page of SEO_PAGES its own HTML file (about.html, ...) with its tags already in it,
// so that search engines and link previews need no JavaScript to read them. All other addresses get app.html, which has
// no tags of a particular page. Also writes sitemap.xml.
export default function seoPlugin({ hidden = false } = {}) {
  let outDir;
  return {
    name: 'seo-pages',
    apply: 'build',
    configResolved(config) {
      outDir = path.resolve(config.root, config.build.outDir);
    },
    async closeBundle() {
      const template = await readFile(path.join(outDir, 'index.html'), 'utf8');
      if (!template.includes(PLACEHOLDER)) throw new Error(`index.html must contain ${PLACEHOLDER}`);

      const pages = Object.values(SEO_PAGES);
      const files = pages.map((page) => [
        page.path === '/' ? 'index.html' : `${page.path.slice(1)}.html`,
        template
          .replace(/<title>.*?<\/title>/s, () => `<title>${escapeHtml(page.title)}</title>`)
          .replace(PLACEHOLDER, () => headTags(page, hidden)),
      ]);
      const urls = pages.map((page) => `  <url><loc>${SITE_URL}${page.path}</loc></url>`).join('\n');
      files.push(
        ['app.html', template.replace(PLACEHOLDER, hidden ? '<meta name="robots" content="noindex" />' : '')],
        [
          'sitemap.xml',
          `<?xml version="1.0" encoding="UTF-8"?>\n<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">\n${urls}\n</urlset>\n`,
        ],
      );
      await Promise.all(
        files.map(async ([name, content]) => {
          const file = path.join(outDir, name);
          await mkdir(path.dirname(file), { recursive: true });
          await writeFile(file, content);
        }),
      );
    },
  };
}
