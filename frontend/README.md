# Ayuvexa frontend

React 19 + Vite 8 + SCSS (CSS Modules), React Router 8, Axios.

## Getting started

```bash
nvm use            # Node 22 (see .nvmrc)
npm install
npm run dev        # http://localhost:3000
```

## Connecting to the API

Every page reads and saves through the Spring Boot API. Start it first, from `backend/ayuvexa-backend`:

```powershell
$env:MOCK_DATA = "false"   # "true" answers with sample data and saves nothing
mvn spring-boot:test-run "-Dspring-boot.run.main-class=com.ayuvexa.backend.LocalServer"
```

Then run `npm run dev` here. The dev server forwards `/api` to `VITE_API_PROXY_TARGET` (`http://localhost:5000`), so no CORS setup is needed.

| Panel  | URL            | Development login        |
| ------ | -------------- | ------------------------ |
| Member | `/login`       | `AYU100245` / `demo@123` |
| Admin  | `/admin/login` | `ADMIN` / `12345`        |

- `src/services/*Service.js` - one function per endpoint, called by `store/api.js`.
- `src/services/api/client.js` - the axios instance: adds the token, signs out on a `401`, and turns every error into `{ status, message, data }`.
- `src/services/api/request.js` - small helpers. Use `postOnce` for anything that moves money: a retry after a lost connection then does not pay twice.
- `src/hooks/usePlan.js` - categories, ranks, packages and rates from `/config`, as set by the admin.
- `src/config/company.js` - website texts, contact details, and the income types that build the menu.
- `src/config/seo.js` - title and description of each public page for search engines. `seoPlugin.js` turns each of these pages into a finished HTML file at build time, so search engines and AI assistants can read it without JavaScript, and writes `sitemap.xml` and `llms.txt`. A new public page must be added here and to `PAGE_FILES` in `seoPlugin.js`, or it is kept out of search results. Its queries belong in `src/store/pageQueries.js`.
- `SEO_API_URL` (build time only, for example `https://…/api`) - the API from which the build reads products, categories and ranks. Without it, those parts and the product pages are filled in only by JavaScript.
- `src/utils/razorpay.js` - opens Razorpay's checkout. A backend with `RAZORPAY_MOCK=true` (the default locally) confirms orders without it.

### Tests

`src/test/fakeApi.js` answers with the backend's sample data (`backend/ayuvexa-backend/src/main/resources/mock`). A test therefore fails if a service calls an endpoint the backend does not have.

## State management (Redux Toolkit)

All app state lives in one Redux store (`src/store/`):

| Slice / API       | Holds                                                       |
| ----------------- | ----------------------------------------------------------- |
| `auth`            | the signed-in session (login, admin login, refresh, logout) |
| `cart`            | cart lines; totals via the `selectCartSummary` selector     |
| `toast`           | notifications, rendered by `<Toaster />`                    |
| `ui`              | layout preferences (collapsed sidebar)                      |
| `api` (RTK Query) | every server request — queries and mutations for all panels |

- **Pages** read data with the generated hooks, e.g. `queryState(useGetMembersQuery())` → `{ data, loading, error, reload }`, and change it with mutation hooks, e.g. `const [reviewKyc] = useReviewKycMutation()`.
- **Cache tags** keep screens in sync: each mutation invalidates the data it changes (approving a withdrawal refreshes the wallet, transactions and dashboard), so pages never reload by hand.
- **Services** (`src/services/*`) stay the transport layer — the endpoints in `store/api.js` call them.
- `useAuth`, `useCart` and `useToast` are thin hooks over the store.
- A listener middleware saves the session, cart and UI preferences to `localStorage`, and clears the API cache when the signed-in user changes.
- Redux DevTools work out of the box in development.

## Member panel menu

Modelled on a classic binary-plan member back office:

| Group           | Screens                                                                                                |
| --------------- | ------------------------------------------------------------------------------------------------------ |
| Dashboard       | Referral links (left / right), account, team, earnings and binary-business tiles, income & rank charts |
| Account         | My Profile, Edit Profile, ID Card (printable), Upload KYC, Change Password, Welcome Letter             |
| Activation      | Activate ID, Top-up Request, Top-up Wallet, Top-up Transfer, Income to Top-up                          |
| My Team         | Genealogy Tree, Direct / Left / Right / All downline (paid & unpaid tabs), Level Wise Downline, Link   |
| Income          | Income Report and one page per incentive type (matching bonus shows the weekly closings)               |
| Ranks & Rewards | Rank ladder, progress and gifts                                                                        |
| Income Wallet   | Wallet Statement, Withdrawal                                                                           |
| Shopping        | Order Now, My Cart, My Orders                                                                          |
| Support         | Complaints and suggestions                                                                             |

### Two wallets

- **Top-up wallet** — filled by approved top-up (fund) requests, transfers from other members and **Income to Top-up**; spent on **Activate ID**. A member can activate their own free ID or any free ID in their downline; the package BV is credited up the tree, as with an admin activation.
- **Income wallet** — incentives are credited here at payout; spent on withdrawals and wallet purchases.

## Admin panel menu

Grouped like a classic MLM back office:

| Group      | Screens                                                                                                            |
| ---------- | ------------------------------------------------------------------------------------------------------------------ |
| Home       | Dashboard — 15 KPI tiles, turnover / orders / region charts, year-wise "Latest update", action queue               |
| Achiever   | Reward Achievers, Deliver Reward (rank gifts)                                                                      |
| Activation | Activate Member (ID top-up with a kit, BV credited up the tree), Activation Report, Wallet Approve, Fund Rejected  |
| Company    | Manage Bank (shown to members on Fund Request), Country, State, City, Products                                     |
| Income     | Income Detail and one page per incentive type (entry or member-wise view)                                          |
| Member     | Add Member, Member Report, Edit Member Profile, Block Member, Join Requests, Member Genealogy, Level Wise Downline |
| Payment    | Make Payment, Withdrawal Requests, Paid Payment, All Transaction, Running Income, Upcoming Payment View            |
| Report     | Orders, Package Deliver Report (joining kits)                                                                      |
| KYC        | Pending, Verified and Rejected KYC                                                                                 |
| Support    | Complaints, Suggestions, View Enquiry (public Contact form)                                                        |

Activation packages and the company bank accounts come from the API; the seeded values are placeholders to confirm.

## Roles & access control (RBAC)

There are two roles, **admin** and **member**. Members cannot sign themselves up: the admin creates every login.

- **Admin → Members → Add Member** creates the member, places them in the binary tree and issues their login (Member ID + password, auto-generated if left blank). The password is shown once; afterwards it can only be reset from **Manage Member**.
- **Public `/register`** submits a _join request_ (no password). **Join by sponsor / referral** = Yes asks for the sponsor's ID and fills in their name; No places the applicant directly under the company. The admin approves it under **Join Requests**, which creates the member and issues the login the same way.
- Admin-issued passwords are temporary by default: the member is held on **Change Password** after their first sign-in.
- **Manage Member** also edits the profile and bank details (members can't change bank details themselves), activates/deactivates the ID, and sets per-member restrictions: _login blocked_, _view payout blocked_, _withdrawal blocked_. These apply immediately, even to a signed-in member.

How it is enforced:

- `src/config/permissions.js` — the single permission table (`PERMISSIONS`, `ROLE_PERMISSIONS`, `RESTRICTIONS`) and `can(subject, permission)`.
- UI: sidebar items (`layouts/navigation.js`) and routes (`handle.permission` in `routes/index.jsx`) declare a permission; `PanelLayout` hides what the user can't use and shows "Access restricted" for a blocked route. `RequireRole` handles role and the temporary-password redirect. Components use `useAuth().can(...)`.
- The backend holds the same table and checks every request; the UI checks are only for convenience. Keep both in step.

Values not in the presentation are placeholders to confirm: matching bonus, TDS and admin charge rates, minimum withdrawal, phone number, address and company bank details.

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
├── config/              env.js (typed env access), constants.js, permissions.js
├── store/               Redux store: slices (auth, cart, toast, ui) + RTK Query api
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
docker build -t ayuvexa-frontend --build-arg VITE_API_BASE_URL=/api .
docker run -p 8080:80 ayuvexa-frontend
```

`nginx.conf` provides SPA fallback routing, gzip, long-term caching for hashed assets, no-cache for `index.html`, and basic security headers. Uncomment the `/api/` block to proxy to the backend container.
