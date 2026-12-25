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
| Admin  | `/admin/login` | `ADMIN` / `12345`        |

- `src/mocks/company.js` � company content, product categories, incentive types and the 15-rank plan from the business presentation.
- `src/mocks/db.js` � a seeded in-memory database (binary tree, incomes, wallet ledger, orders�). Changes made in the UI are saved (see below).
- `src/services/*Service.js` � every page talks to these. Each call returns a Promise shaped like an API response, so swapping in `apiClient` calls later doesn't touch the pages.

Mock data changes are saved to `localStorage` (`mlm.mockDb`), so members and logins the admin creates survive a reload. Delete that key to reset the demo data.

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
- **Services** (`src/services/*`) stay the transport layer — the endpoints in `store/api.js` call them. Swapping the mock for the real backend means changing the services only.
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

The mock data snapshot version changed with this split, so a previously saved `mlm.mockDb` is discarded and the demo data starts fresh.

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

Activation packages (`ACTIVATION_PACKAGES` in `src/mocks/company.js`) and the company bank accounts are placeholders to confirm.

## Roles & access control (RBAC)

There are two roles, **admin** and **member**. Members cannot sign themselves up: the admin creates every login.

- **Admin → Members → Add Member** creates the member, places them in the binary tree and issues their login (Member ID + password, auto-generated if left blank). The password is shown once; afterwards it can only be reset from **Manage Member**.
- **Public `/register`** submits a _join request_ (no password). **Join by sponsor / referral** = Yes asks for the sponsor's ID and fills in their name; No places the applicant directly under the company. The admin approves it under **Join Requests**, which creates the member and issues the login the same way.
- Admin-issued passwords are temporary by default: the member is held on **Change Password** after their first sign-in.
- **Manage Member** also edits the profile and bank details (members can't change bank details themselves), activates/deactivates the ID, and sets per-member restrictions: _login blocked_, _view payout blocked_, _withdrawal blocked_. These apply immediately, even to a signed-in member.
- Seeded members other than the demo member have no login until the admin issues one (Members → "No login" tab).

How it is enforced:

- `src/config/permissions.js` — the single permission table (`PERMISSIONS`, `ROLE_PERMISSIONS`, `RESTRICTIONS`) and `can(subject, permission)`.
- UI: sidebar items (`layouts/navigation.js`) and routes (`handle.permission` in `routes/index.jsx`) declare a permission; `PanelLayout` hides what the user can't use and shows "Access restricted" for a blocked route. `RequireRole` handles role and the temporary-password redirect. Components use `useAuth().can(...)`.
- "Server": every protected service call starts with `authorize(permission, { memberId })` (`src/services/authz.js`), which resolves the caller from the bearer token, checks the same table and stops members from reading other members' data. The real backend must enforce the same rules — the UI checks are only for convenience.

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
docker build -t mlm-frontend --build-arg VITE_API_BASE_URL=/api .
docker run -p 8080:80 mlm-frontend
```

`nginx.conf` provides SPA fallback routing, gzip, long-term caching for hashed assets, no-cache for `index.html`, and basic security headers. Uncomment the `/api/` block to proxy to the backend container.
