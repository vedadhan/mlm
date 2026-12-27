import { mkdir, readFile, rm, writeFile } from 'node:fs/promises';
import path from 'node:path';
import { pathToFileURL } from 'node:url';

import { build } from 'vite';

import { COMPANY, FAQ } from './src/config/company.js';
import { ROUTES, toPath } from './src/config/constants.js';
import { SEO_PAGES, SITE_URL, STRUCTURED_DATA } from './src/config/seo.js';

const HEAD = '<!-- seo -->';
const ROOT = '<div id="root"></div>';
const MANIFEST = '.vite/manifest.json';
const PRODUCT_PAGE = 'src/pages/public/ProductDetail/ProductDetail.jsx';

// The file of each page, to load its styles and script together with the HTML
const PAGE_FILES = {
  [ROUTES.HOME]: 'src/pages/public/Home/Home.jsx',
  [ROUTES.ABOUT]: 'src/pages/public/About/About.jsx',
  [ROUTES.MISSION]: 'src/pages/public/About/About.jsx',
  [ROUTES.VISION]: 'src/pages/public/About/About.jsx',
  [ROUTES.PRODUCTS]: 'src/pages/public/Products/Products.jsx',
  [ROUTES.BUSINESS_PLAN]: 'src/pages/public/BusinessPlan/BusinessPlan.jsx',
  [ROUTES.FAQ]: 'src/pages/public/Faq/Faq.jsx',
  [ROUTES.CONTACT]: 'src/pages/public/Contact/Contact.jsx',
  [ROUTES.LOGIN]: 'src/pages/auth/Login/Login.jsx',
  [ROUTES.REGISTER]: 'src/pages/auth/Register/Register.jsx',
};

const escapeHtml = (text) =>
  text.replaceAll('&', '&amp;').replaceAll('"', '&quot;').replaceAll('<', '&lt;').replaceAll('>', '&gt;');

const absolute = (url) => new URL(url, SITE_URL).href;

function structuredData({ path: route, product }) {
  if (route === ROUTES.HOME) return STRUCTURED_DATA;
  if (route === ROUTES.FAQ) {
    return {
      '@context': 'https://schema.org',
      '@type': 'FAQPage',
      mainEntity: FAQ.map(({ question, answer }) => ({
        '@type': 'Question',
        name: question,
        acceptedAnswer: { '@type': 'Answer', text: answer },
      })),
    };
  }
  if (!product) return null;
  return {
    '@context': 'https://schema.org',
    '@type': 'Product',
    name: product.name,
    description: product.description,
    sku: product.sku,
    image: product.imageUrl ? absolute(product.imageUrl) : undefined,
    url: `${SITE_URL}${route}`,
    brand: { '@type': 'Brand', name: COMPANY.name },
  };
}

function headTags(page) {
  const title = escapeHtml(page.title);
  const description = escapeHtml(page.description);
  const url = `${SITE_URL}${page.path}`;
  const tags = [
    `<meta name="description" content="${description}" />`,
    `<link rel="canonical" href="${url}" />`,
    `<meta property="og:type" content="website" />`,
    `<meta property="og:site_name" content="${escapeHtml(COMPANY.name)}" />`,
    `<meta property="og:title" content="${title}" />`,
    `<meta property="og:description" content="${description}" />`,
    `<meta property="og:url" content="${url}" />`,
    `<meta property="og:image" content="${absolute(page.product?.imageUrl ?? COMPANY.logo)}" />`,
    `<meta name="twitter:card" content="summary" />`,
  ];
  const data = structuredData(page);
  if (data) {
    tags.push(
      `<script type="application/ld+json">${JSON.stringify(data).replaceAll('<', '\\u003c')}</script>`,
    );
  }
  return tags;
}

// Tags that load the styles and scripts of a page with the HTML, instead of after the main script has run
function assetTags(manifest, file, template) {
  const styles = new Set();
  const scripts = new Set();
  const visit = (key) => {
    const chunk = manifest[key];
    if (!chunk) throw new Error(`${key} is not in the build. Correct PAGE_FILES in seoPlugin.js.`);
    if (scripts.has(chunk.file)) return;
    scripts.add(chunk.file);
    chunk.imports?.forEach(visit);
    chunk.css?.forEach((css) => styles.add(css));
  };
  visit(file);
  const missing = (asset) => !template.includes(`/${asset}"`);
  return [
    ...[...styles].filter(missing).map((css) => `<link rel="stylesheet" crossorigin href="/${css}" />`),
    ...[...scripts].filter(missing).map((js) => `<link rel="modulepreload" crossorigin href="/${js}" />`),
  ];
}

function fontTags(manifest) {
  return Object.values(manifest)
    .map((chunk) => chunk.file)
    .filter((file) => /(inter|playfair-display)-latin-wght-normal.*\.woff2$/.test(file))
    .map((file) => `<link rel="preload" as="font" type="font/woff2" crossorigin href="/${file}" />`);
}

async function fetchData(apiUrl) {
  if (!apiUrl) return null;
  const get = async (route) => {
    const response = await fetch(`${apiUrl.replace(/\/$/, '')}${route}`, {
      signal: AbortSignal.timeout(60_000),
    });
    if (!response.ok) throw new Error(`SEO_API_URL: ${route} answered ${response.status}`);
    return response.json();
  };
  const [config, products] = await Promise.all([get('/config'), get('/products')]);
  return { config, products };
}

const productPage = (product) => ({
  path: toPath(ROUTES.PRODUCT_DETAIL, { productId: product.id }),
  title: `${product.name} | ${COMPANY.name}`,
  description: product.description || `${product.name} by ${COMPANY.legalName}`,
  product,
});

// A summary of the website for AI assistants: https://llmstxt.org
function llmsText(pages) {
  const link = ({ path: route, title, description }) =>
    `- [${title.split(' | ')[0]}](${SITE_URL}${route}): ${description}`;
  const products = pages.filter((page) => page.product);
  return [
    `# ${COMPANY.name}`,
    `> ${SEO_PAGES[ROUTES.HOME].description}`,
    `## Pages\n\n${pages
      .filter((page) => !page.product)
      .map(link)
      .join('\n')}`,
    products.length > 0 && `## Products\n\n${products.map(link).join('\n')}`,
    `## Questions and answers\n\n${FAQ.map(({ question, answer }) => `### ${question}\n\n${answer}`).join('\n\n')}`,
  ]
    .filter(Boolean)
    .join('\n\n')
    .concat('\n');
}

const sitemap = (pages) =>
  [
    '<?xml version="1.0" encoding="UTF-8"?>',
    '<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">',
    ...pages.map((page) => `  <url><loc>${SITE_URL}${page.path}</loc></url>`),
    '</urlset>\n',
  ].join('\n');

// After the build, writes every public page as a finished HTML file (about.html, ...). Search engines, AI assistants and
// link previews can then read it without JavaScript, and visitors see it sooner. All other addresses get app.html,
// which is empty until the app starts. Also writes sitemap.xml and llms.txt.
// With apiUrl, products, categories and ranks are included, and every product gets its own file.
export default function seoPlugin({ hidden = false, apiUrl } = {}) {
  let config;
  return {
    name: 'seo-pages',
    apply: (_config, { command, isSsrBuild }) => command === 'build' && !isSsrBuild,
    config: () => ({ build: { manifest: true } }),
    configResolved(resolved) {
      config = resolved;
    },
    async closeBundle(error) {
      if (error) return;
      const outDir = path.resolve(config.root, config.build.outDir);
      const [template, manifest, data] = await Promise.all([
        readFile(path.join(outDir, 'index.html'), 'utf8'),
        readFile(path.join(outDir, MANIFEST), 'utf8').then(JSON.parse),
        fetchData(apiUrl),
      ]);
      if (!template.includes(HEAD) || !template.includes(ROOT)) {
        throw new Error(`index.html must contain ${HEAD} and ${ROOT}`);
      }
      if (!data) config.logger.warn('SEO_API_URL is not set: products are not in the finished HTML pages.');

      // Inside node_modules so that the packages it imports are found
      const serverDir = path.join(config.root, `node_modules/.prerender-${process.pid}`);
      const pages = [...Object.values(SEO_PAGES), ...(data?.products ?? []).map(productPage)];
      const files = [];
      try {
        await build({
          root: config.root,
          mode: config.mode,
          logLevel: 'warn',
          build: { ssr: 'src/entry-server.jsx', outDir: serverDir, copyPublicDir: false, sourcemap: false },
        });
        const { render } = await import(pathToFileURL(path.join(serverDir, 'entry-server.js')).href);

        const robots = hidden ? ['<meta name="robots" content="noindex" />'] : [];
        const shared = [...robots, ...fontTags(manifest)];
        const fill = (tags) => template.replace(HEAD, () => tags.join('\n    '));
        files.push(['app.html', fill(shared)]);
        for (const page of pages) {
          const file = page.product ? PRODUCT_PAGE : PAGE_FILES[page.path];
          const tags = [...headTags(page), ...shared, ...assetTags(manifest, file, template)];
          // One after the other: there may be hundreds of products
          // oxlint-disable-next-line no-await-in-loop
          const html = await render(page.path, data);
          files.push([
            page.path === '/' ? 'index.html' : `${page.path.slice(1)}.html`,
            fill(tags)
              .replace(/<title>.*?<\/title>/s, () => `<title>${escapeHtml(page.title)}</title>`)
              .replace(/\s*<noscript>.*?<\/noscript>/s, '')
              .replace(ROOT, () => `<div id="root">${html}</div>`),
          ]);
        }
      } finally {
        await rm(serverDir, { recursive: true, force: true });
      }

      const leak = files.find(([, content]) => content.includes(COMPANY.emailParts.join('@')));
      if (leak) throw new Error(`${leak[0]} contains the email address in plain text. Use <ContactLink>.`);

      files.push(['sitemap.xml', sitemap(pages)], ['llms.txt', llmsText(pages)]);
      await Promise.all(
        files.map(async ([name, content]) => {
          const file = path.join(outDir, name);
          await mkdir(path.dirname(file), { recursive: true });
          await writeFile(file, content);
        }),
      );
      await rm(path.join(outDir, path.dirname(MANIFEST)), { recursive: true });
    },
  };
}
