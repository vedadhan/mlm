# MLM — Frontend

React 19 + Vite 8 + SCSS (CSS Modules), React Router 8, Axios.

## Getting started

```bash
nvm use            # Node 22 (see .nvmrc)
npm install
npm run dev        # http://localhost:3000
```

## Demo (mock data)

The UI currently runs entirely on mock data � no backend is needed.

| Panel  | URL            | Login                    |
| ------ | -------------- | ------------------------ |
| Member | `/login`       | `AYU100245` / `demo@123` |
| Admin  | `/admin/login` | `admin` / `admin@123`    |

- `src/mocks/company.js` � company content, product categories, incentive types and the 15-rank plan from the business presentation.
- `src/mocks/db.js` � a seeded in-memory database (binary tree, incomes, wallet ledger, orders�). Changes made in the UI persist until the page is reloaded.
- `src/services/*Service.js` � every page talks to these. Each call returns a Promise shaped like an API response, so swapping in `apiClient` calls later doesn't touch the pages.

Values not in the presentation are placeholders to confirm: matching bonus (`MATCHING_INCOME_PER_BV`), TDS / admin charge rates, minimum withdrawal, phone number, address and company bank details.

## Scripts

| Script                  | Purpose                                               |
| ----------------------- | ----------------------------------------------------- |
| `npm run dev`           | Dev server with HMR; `/api` proxied to the backend    |
| `npm run build`         | Production build to `dist/` (uses `.env.production`)  |
| `npm run build:staging` | Staging build (uses `.env.staging`)                   |
| `npm run preview`       | Serve the production build locally                    |
| `npm run lint` / `:fix` | JS/JSX linting (oxlint)                               |
| `npm run lint:styles`   | SCSS linting (stylelint)                              |
| `npm run format`        | Format everything with Prettier                       |
| `npm test`              | Vitest in watch mode                                  |
| `npm run test:coverage` | Tests with coverage report                            |
| `npm run validate`      | Lint + style lint + format check + tests + build (CI) |

A pre-commit hook (husky + lint-staged) lints and formats staged files.

## Project structure

```
src/
├── components/common/   Reusable UI (Button, Loader, …) — Component.jsx + Component.module.scss
├── config/              env.js (typed env access), constants.js
├── hooks/               Custom hooks
├── layouts/             Page shells (header/footer + <Outlet />)
├── pages/               Route-level components (lazy-loaded)
├── routes/              Router definition
├── services/            API layer — api/client.js (axios instance) + one service per resource
├── styles/              Global SCSS (see below)
├── test/                Test setup
└── utils/               Pure helpers
```

Import from `src` using the `@/` alias: `import Button from '@/components/common/Button/Button'`.

## Styling (SCSS)

```
styles/
├── abstracts/   _variables, _functions, _mixins  (no CSS output)
├── base/        _root (CSS custom properties / theme), _reset, _typography, _utilities
└── main.scss    Global entry, imported once in main.jsx
```

- **Abstracts are auto-injected** into every `.scss` file processed by Vite, so components can use `$variables`, `space(4)`, `fs('lg')`, `rem(24)`, `z('modal')`, `@include mq('md')`, `@include flex(...)` etc. without importing anything.
- **Component styles** use CSS Modules: `Foo.module.scss` → `import styles from './Foo.module.scss'` → `className={styles.title}`. Use camelCase class names.
- **Colors** come from CSS custom properties (`var(--color-primary)`) defined in `base/_root.scss`. A dark theme is defined under `[data-theme='dark']` — set that attribute on `<html>` to switch.
- Partials loaded with `@use` inside `styles/` must add `@use 'abstracts' as *;` themselves (auto-injection only applies to entry files).

## Environment variables

Defined in `.env.development`, `.env.staging`, `.env.production`; see `.env.example` for all keys. Put personal overrides in `.env.local` (git-ignored). Only `VITE_*` variables reach the browser and are **public** — never put secrets in them. Read them through `src/config/env.js`.

## Deployment (Docker + nginx)

```bash
docker build -t mlm-frontend --build-arg VITE_API_BASE_URL=/api .
docker run -p 8080:80 mlm-frontend
```

`nginx.conf` provides SPA fallback routing, gzip, long-term caching for hashed assets, no-cache for `index.html`, and basic security headers. Uncomment the `/api/` block to proxy to the backend container.
