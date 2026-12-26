# Ayuvexa Lifecare: MLM Architecture and API Specification

**Status:** revision 2. All seven phases of the [build order](#11-suggested-build-order) are built in `ayuvexa-backend`.
**Changed in revision 2:** spillover placement, configurable pair matching with caps, direct referral bonus, BV summary endpoints, and the three-step Razorpay flow.
**Target:** Spring Boot 4.2.1, Java 17, package `com.ayuvexa.backend` (the existing `backend/ayuvexa-backend` project).

## Contents

1. [Decisions to confirm](#1-decisions-to-confirm)
2. [Sources and how conflicts were resolved](#2-sources-and-how-conflicts-were-resolved)
3. [Architecture](#3-architecture)
4. [Database schema](#4-database-schema)
5. [Business rules](#5-business-rules)
6. [API conventions](#6-api-conventions)
7. [Response models](#7-response-models)
8. [REST API](#8-rest-api)
9. [Frontend integration](#9-frontend-integration)
10. [Screen coverage](#10-screen-coverage)
11. [Suggested build order](#11-suggested-build-order)

---

## 1. Decisions to confirm

Each item has a default that the rest of this document uses. None of them blocks code generation, because every figure is a setting. Items 1 to 4 must be settled **before live orders are taken**.

Already decided: the binary plan with spillover, a direct referral bonus, Razorpay with wallet and split payments, and PostgreSQL 16 on Google Cloud.

| # | Question | Default used here | Why it matters |
| --- | --- | --- | --- |
| 1 | **Matching percentage and cap.** The PDF names a "Weekly Matching Bonus" but gives no percentage or cap. | 100% of matched BV (the frontend's ₹1 per BV placeholder), capped at ₹5,000 a week (the demo screens' apparent cap) | At 100% the plan can pay out more than it collects. See [5.5](#55-matching-bonus-solvency). |
| 2 | **Direct referral percentage.** This bonus is required, but it is not among the PDF's six incentives. | 5% of the BV of each product purchase or package by a directly sponsored member | The figure is a placeholder. The bonus is based on product volume, never on sign-up, because Indian direct selling rules target payment for recruitment. Get legal advice, especially on paying it for activation kits (`direct.on_activation`). |
| 3 | **Double admin charge.** The frontend deducts 5% admin charge when income is calculated and another 5% on withdrawal. | Keep both, as the frontend shows | A member loses about 11.65% in total (2% TDS + 5%, then 5% of the rest). The demo screens deduct once, at withdrawal. |
| 4 | **Razorpay approval.** | Razorpay is built in; mock mode is used until keys exist | Gateways commonly restrict MLM businesses. Get Razorpay's written approval early. |
| 5 | **KYC needed to withdraw.** The mock accepts Aadhaar *or* bank approval; the page text says KYC must be approved. | All three documents approved | Stricter than the mock. The setting `withdrawal.kyc_policy` can relax it to `ANY`. |
| 6 | **Do product orders add BV to uplines?** The mock adds upline BV only for activations, but its seed data and the PDF treat purchases as group volume. | Yes, on payment | Without this, repurchases never earn anyone a matching bonus. |
| 7 | **Does any purchase activate a free ID?** In the mock a ₹98 toothpaste activates an ID, bypassing the ₹2,500 kit. | Yes, as in the mock; the minimum is a setting | Consider setting `activation.min_order_dp` to 2500. |
| 8 | **Rank rule.** The PDF says "2500 DP = AYU-Spark Qualified" *and* lists BV criteria. Are these joint or alternative? | All conditions must be met | Alternative paths would promote members much sooner. |
| 9 | **When is retail profit paid?** The frontend credits MRP − DP to the wallet. | Only on orders where the company collected the full MRP | If a member buys at DP and resells, they already hold the margin. Crediting it again pays twice. |

| 10 | **Direct referral amount per package.** The "My Veda" presentation pays ₹1,000 per activation. | 5% of the BV (₹25 on the starter kit) until an amount is set on the package | ₹1,000 is 40% of a ₹2,500 package. |
| 11 | **Weekly matching cap per package.** | The general ₹5,000 until an amount is set on the package | |
| 12 | **Most the company pays out per ₹100 of sales.** | No limit; the level, pool and royalty bonuses cannot be switched on without one | Without it the bonuses add up to more than a sale can carry. See [5.14](#514-additions-from-the-my-veda-presentation). |
| 13 | **Who receives the last 25% of the buyback bonus?** The presentation explains only 75%. | Nobody; it stays with the company | |

Placeholders the frontend README already flags as unconfirmed: TDS rate, admin charge, minimum withdrawal, activation packages, company bank accounts, phone and address. All of these are database settings or master data here, so they can change without a release.

---

## 2. Sources and how conflicts were resolved

| Source | What it is | Used for |
| --- | --- | --- |
| `frontend/src/services`, `mocks`, `config`, `store` | JavaScript (no TypeScript types). The services define every request and response. | **The API contract.** Response shapes in section 7 were captured by running these services. |
| `frontend/docs/AYUVEXA LIFECARE PVT. LTD..pdf` | The company's business plan | **The compensation plan**: 6 incentives and 15 ranks |
| `frontend/docs/ADMIN_SCREEN.docx` (31 screenshots) | A generic third-party "BinaryPlan" demo | Feature coverage and extra fields |
| `frontend/docs/USER_SCREEN.docx` (28 screenshots) | The same demo's member panel | Feature coverage and extra fields |
| "My Veda" presentation (29 slides, not in the repository) | Another company's plan that the client wants to follow for details | What the Ayuvexa PDF leaves open, and the additions in [5.14](#514-additions-from-the-my-veda-presentation) |

The Word files are named `ADMIN_SCREEN.docx` and `USER_SCREEN.docx` (singular). The PDF is the client's own document and the only source for the real plan.

**What the PDF confirms:** a two-leg plan (every rank lists *Left Group BV* and *Right Group BV*), matching paid **weekly**, incentives "paid on the sales of products", free registration, and retail profit as MRP − DP.

**What the PDF leaves out:** the matching percentage, any cap, what happens to unmatched BV, placement rules, and any direct referral bonus. These come from your requirements, with placeholder figures from the frontend or demo.

**Order of precedence:** the frontend decides the JSON, your written requirements and the PDF decide the plan rules, and the demo screens fill gaps.

Where the demo and the real plan differ:

| Topic | Demo screens | This specification |
| --- | --- | --- |
| Matching unit | Pairs / PV (1 PV per ₹1,500 package), capped at ₹5,000 per closing | BV, at a percentage, capped at ₹5,000 a week by default |
| Rewards | Cooler, laptop, car, by pair count | Gifts for the 15 ranks |
| Direct income | Fixed amount per activation | Percentage of the purchase's BV |
| Level income | Fixed amount per level | Percentages of the package's PV, off by default; see 5.14 |
| Manage Bank | List of bank names | Company collection accounts, as in the frontend |
| Member password | Displayed in plain text on the profile | Never stored or displayed; hash only |

---

## 3. Architecture

A single deployable Spring Boot application with one package per module. The commission engine needs to update BV, wallets and orders in one transaction, which a monolith makes simple.

```mermaid
flowchart LR
  UI[React app] -->|/api, Bearer JWT| SEC[Security filter chain]
  SEC --> C[Controllers]
  C --> S[Module services]
  S --> DB[(PostgreSQL)]
  S --> FS[(Private file storage)]
  S <--> PG[Razorpay]
  J[Cloud Scheduler] -->|OIDC token| SEC
```

| Package | Responsibility |
| --- | --- |
| `auth` | Login, JWT, sessions, passwords |
| `member` | Profile, KYC, bank details, restrictions, join requests |
| `network` | Placement tree, sponsor links, BV posting |
| `compensation` | Weekly and monthly closing, ranks, incomes, payouts |
| `wallet` | Wallets, ledger, fund requests, transfers, withdrawals |
| `catalog` | Categories, products, batches, stock |
| `order` | Cart, orders, invoices |
| `payment` | Razorpay client, mock client, signature checks, webhooks, refunds |
| `activation` | Packages, ID activation, kit delivery |
| `support` | Tickets, enquiries |
| `admin` | Dashboard, reports, masters, settings |
| `common` | Errors, IDs, audit log, idempotency |

**Runtime settings the frontend already expects**

- `server.port=${PORT:5000}` and `server.servlet.context-path=/api` (from `.env.development` and `nginx.conf`).
- Razorpay keys come from the environment: `RAZORPAY_KEY_ID`, `RAZORPAY_KEY_SECRET`, `RAZORPAY_WEBHOOK_SECRET`. Set all three or none. **Without them only wallet orders work**; online payment answers `502`. Mock mode is a separate switch, `RAZORPAY_MOCK=true`, so that a missing key can never give products away. The `local` profile switches it on.
- Development is proxied by Vite, so no CORS is needed there. In production allow only the site's own origin.

**Dependencies to add to `pom.xml`:** Security, Data JPA, Validation, Actuator, Flyway, the PostgreSQL driver, a JWT library, and a PDF library for invoices. Tests run on a real PostgreSQL 16 started by the `embedded-postgres` library, because the tree queries depend on PostgreSQL. It needs no Docker.

**Deployment (Google Cloud, region `asia-south1`)**

| Need | Service |
| --- | --- |
| Application | Cloud Run. The server port comes from the `PORT` variable, defaulting to 5000. |
| Database | Cloud SQL for PostgreSQL 16. Keep the connection pool small, because each Cloud Run instance has its own. |
| KYC files, receipts, product images | Cloud Storage; private bucket for KYC and receipts, mounted into Cloud Run as a folder (`FILES_DIR`) |
| Secrets | Secret Manager: Razorpay keys, `JWT_SECRET`, `DATA_ENCRYPTION_KEY`, database password |
| Scheduled jobs | Cloud Scheduler, 2 jobs, see [5.13](#513-scheduled-jobs-ist) |

### 3.1 Authentication

- **Token:** a signed JWT, valid for 60 minutes. Claims: `sub` (member ID or `ADMIN`), `role` (`ROLE_USER` or `ROLE_ADMIN`), `sid` (session ID), `iat`, `exp`.
- **Renewal without a refresh token:** the frontend calls `getSession` at start-up and on every window focus, and stores the token that comes back. `GET /auth/session` therefore returns a fresh token each time, up to 12 hours after login. No frontend change is needed.
- **Immediate revocation:** each request checks the `auth_sessions` row and the member's restrictions. Blocking a login or resetting a password takes effect on the next request.
- **Passwords:** BCrypt (cost 12), minimum 8 characters.
- **First admin:** created from the environment variables `ADMIN_USERNAME` and `ADMIN_PASSWORD`. The demo login `ADMIN / 12345` must not exist outside local development.
- **Lockout:** 5 failed attempts lock the account for 15 minutes (`429`).

The JWT uses `ROLE_USER` / `ROLE_ADMIN`; the JSON sent to the frontend uses `"member"` / `"admin"`, because `config/permissions.js` depends on those values.

### 3.2 Authorization

Every endpoint in section 8 lists a role and, where relevant, one of the permissions from `config/permissions.js`. Checks run in this order:

1. Valid token and live session, otherwise `401`.
2. Login not blocked, otherwise `401` (this signs the member out in the UI).
3. The role holds the permission, and no restriction removes it, otherwise `403`.
4. A temporary password is not pending, otherwise `403`. Only viewing the profile or dashboard and changing the password are allowed.
5. For `/members/{memberId}/...`, a `ROLE_USER` caller must *be* that member, otherwise `403`.

| Restriction | Effect |
| --- | --- |
| `login` | Cannot sign in; current sessions end |
| `payout` | Income endpoints return `403`; the dashboard hides income figures |
| `withdrawal` | Withdrawals, transfers and income-to-top-up return `403` |

Admins cannot call member-only actions such as withdrawing or ordering. This matches `rbac.test.js`.

---

## 4. Database schema

**Conventions**

- Primary keys are `BIGINT` identities. Public codes (`AYU100245`, `ORD7102`) are separate unique columns filled from sequences. The API only ever exposes codes.
- Money is `NUMERIC(14,2)` in rupees. BV is `BIGINT`. PV is `NUMERIC(12,2)`.
- Timestamps are `TIMESTAMPTZ` in UTC. Business periods (day, week, month) use `Asia/Kolkata`.
- Every table also has `created_at` and `updated_at`, omitted below.
- Encrypted columns use application-level AES-GCM.

### 4.1 Overview

```mermaid
erDiagram
  members ||--o| users : "signs in as"
  members ||--o{ members : "sponsors / parents"
  members ||--o{ kyc_documents : uploads
  members ||--|{ wallets : owns
  wallets ||--o{ wallet_entries : records
  members ||--o{ bv_entries : generates
  members ||--o{ member_period_bv : accumulates
  members ||--o{ incomes : earns
  members ||--o{ matching_closings : "closed weekly"
  members ||--o{ member_ranks : achieves
  members ||--o| carts : has
  members ||--o{ orders : places
  orders ||--|{ order_items : contains
  orders ||--o| payments : "paid by"
  orders ||--o| invoices : billed
  products ||--o{ product_batches : "stocked in"
  products }o--|| categories : "belongs to"
  order_items ||--o{ order_item_batches : "picked from"
  members ||--o{ activations : receives
  members ||--o{ withdrawals : requests
  members ||--o{ fund_requests : submits
```

### 4.2 Auth and members

```sql
CREATE TABLE users (
  id                   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  username             VARCHAR(50)  NOT NULL UNIQUE,      -- member code, or ADMIN
  member_id            BIGINT UNIQUE,                     -- FK to members; null for admins
  display_name         VARCHAR(120) NOT NULL,
  email                VARCHAR(160) NOT NULL,
  password_hash        VARCHAR(100) NOT NULL,
  role                 VARCHAR(20)  NOT NULL CHECK (role IN ('ROLE_USER','ROLE_ADMIN')),
  must_change_password BOOLEAN      NOT NULL DEFAULT TRUE,
  password_issued_at   TIMESTAMPTZ  NOT NULL,
  failed_attempts      INT          NOT NULL DEFAULT 0,
  locked_until         TIMESTAMPTZ
);

CREATE TABLE auth_sessions (
  id          UUID PRIMARY KEY,                           -- JWT "sid"
  user_id     BIGINT NOT NULL REFERENCES users(id),
  expires_at  TIMESTAMPTZ NOT NULL,                       -- login time + 12 h
  revoked_at  TIMESTAMPTZ,
  ip          VARCHAR(45),
  user_agent  VARCHAR(255)
);

CREATE TABLE members (
  id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  code          VARCHAR(12)  NOT NULL UNIQUE,             -- AYU + 6 digits, see note
  name          VARCHAR(120) NOT NULL,
  email         VARCHAR(160) NOT NULL UNIQUE,             -- stored lower-case
  mobile        VARCHAR(10)  NOT NULL UNIQUE,
  dob           DATE,
  gender        VARCHAR(10),
  father_name   VARCHAR(120),                             -- from the demo screens
  alt_phone     VARCHAR(15),                              -- from the demo screens
  address       VARCHAR(255) NOT NULL DEFAULT '',
  city          VARCHAR(80),
  state         VARCHAR(80),
  country       VARCHAR(80)  NOT NULL DEFAULT 'India',
  pincode       VARCHAR(6),
  pan_encrypted BYTEA,
  nominee_name     VARCHAR(120),
  nominee_relation VARCHAR(30),
  photo_file_id BIGINT,

  -- network
  sponsor_id    BIGINT REFERENCES members(id),            -- null = the company
  parent_id     BIGINT REFERENCES members(id),            -- null = top of a tree
  position      VARCHAR(5) NOT NULL CHECK (position IN ('LEFT','RIGHT')),
  depth         INT NOT NULL DEFAULT 0,

  -- running totals, changed only by the network module
  left_count    INT    NOT NULL DEFAULT 0,
  right_count   INT    NOT NULL DEFAULT 0,
  self_bv       BIGINT NOT NULL DEFAULT 0,
  self_dp       NUMERIC(14,2) NOT NULL DEFAULT 0,
  left_bv       BIGINT NOT NULL DEFAULT 0,                -- lifetime
  right_bv      BIGINT NOT NULL DEFAULT 0,                -- lifetime
  rank_self_bv  BIGINT NOT NULL DEFAULT 0,                -- the same four without undelivered orders, for ranks
  rank_self_dp  NUMERIC(14,2) NOT NULL DEFAULT 0,
  rank_left_bv  BIGINT NOT NULL DEFAULT 0,
  rank_right_bv BIGINT NOT NULL DEFAULT 0,
  carry_forward_left_bv  BIGINT NOT NULL DEFAULT 0,       -- unmatched after the last closing
  carry_forward_right_bv BIGINT NOT NULL DEFAULT 0,
  rank_level    INT    NOT NULL DEFAULT 0,

  status        VARCHAR(10) NOT NULL DEFAULT 'INACTIVE' CHECK (status IN ('ACTIVE','INACTIVE')),
  joined_at     TIMESTAMPTZ NOT NULL,
  activated_at  TIMESTAMPTZ,
  kyc_status    VARCHAR(15) NOT NULL DEFAULT 'NOT_UPLOADED',
  block_login      BOOLEAN NOT NULL DEFAULT FALSE,
  block_payout     BOOLEAN NOT NULL DEFAULT FALSE,
  block_withdrawal BOOLEAN NOT NULL DEFAULT FALSE
);
CREATE UNIQUE INDEX ux_members_slot ON members(parent_id, position) WHERE parent_id IS NOT NULL;
CREATE INDEX ix_members_sponsor ON members(sponsor_id);
ALTER TABLE users ADD FOREIGN KEY (member_id) REFERENCES members(id);

CREATE TABLE member_bank_accounts (
  member_id       BIGINT PRIMARY KEY REFERENCES members(id),
  account_name    VARCHAR(120),
  account_encrypted BYTEA,
  account_last4   VARCHAR(4),
  account_type    VARCHAR(10) CHECK (account_type IN ('SAVINGS','CURRENT')),
  ifsc            VARCHAR(11),
  bank_name       VARCHAR(120),
  branch          VARCHAR(160)
);

CREATE TABLE stored_files (
  id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  storage_key  VARCHAR(255) NOT NULL UNIQUE,              -- private bucket or folder
  file_name    VARCHAR(255) NOT NULL,
  content_type VARCHAR(100) NOT NULL,
  size_bytes   BIGINT NOT NULL,
  sha256       CHAR(64) NOT NULL
);

CREATE TABLE kyc_documents (
  id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  member_id    BIGINT NOT NULL REFERENCES members(id),
  doc_type     VARCHAR(10) NOT NULL CHECK (doc_type IN ('AADHAAR','PAN','BANK')),
  file_id      BIGINT NOT NULL REFERENCES stored_files(id),
  status       VARCHAR(10) NOT NULL CHECK (status IN ('PENDING','APPROVED','REJECTED')),
  remark       VARCHAR(255),
  uploaded_at  TIMESTAMPTZ NOT NULL,
  reviewed_by  BIGINT REFERENCES users(id),
  reviewed_at  TIMESTAMPTZ,
  is_current   BOOLEAN NOT NULL DEFAULT TRUE              -- older uploads are kept
);
CREATE UNIQUE INDEX ux_kyc_current ON kyc_documents(member_id, doc_type) WHERE is_current;

CREATE TABLE join_requests (
  id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  code         VARCHAR(12) NOT NULL UNIQUE,               -- JR5001
  name VARCHAR(120) NOT NULL, email VARCHAR(160) NOT NULL, mobile VARCHAR(10) NOT NULL,
  dob DATE NOT NULL, gender VARCHAR(10) NOT NULL,
  city VARCHAR(80) NOT NULL, state VARCHAR(80) NOT NULL, pincode VARCHAR(6) NOT NULL,
  sponsor_id   BIGINT REFERENCES members(id),
  position     VARCHAR(5) NOT NULL,
  status       VARCHAR(10) NOT NULL CHECK (status IN ('PENDING','APPROVED','REJECTED')),
  requested_at TIMESTAMPTZ NOT NULL,
  member_id    BIGINT REFERENCES members(id),             -- set on approval
  remark       VARCHAR(255),
  reviewed_by  BIGINT REFERENCES users(id),
  reviewed_at  TIMESTAMPTZ
);
```

> **Member code length.** `useMemberLookup.js` starts searching at 9 characters, so codes must be at least that long: `AYU` plus 6 digits.
>
> **The company is not a member.** `AYU100001` is a fixed setting. A null `sponsor_id` is sent to the UI as that ID with the name "Ayuvexa Lifecare".

### 4.3 Network and compensation

```sql
CREATE TABLE bv_entries (                                 -- append-only source of truth for BV
  id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  member_id    BIGINT NOT NULL REFERENCES members(id),    -- the buyer
  source_type  VARCHAR(20) NOT NULL CHECK (source_type IN ('ORDER','ACTIVATION','REVERSAL','ADJUSTMENT')),
  source_ref   VARCHAR(20) NOT NULL,
  bv           BIGINT NOT NULL,                           -- negative for reversals
  pv           NUMERIC(12,2) NOT NULL DEFAULT 0,
  dp_amount    NUMERIC(14,2) NOT NULL DEFAULT 0,
  posted_at    TIMESTAMPTZ NOT NULL,
  UNIQUE (source_type, source_ref)
);

CREATE TABLE member_period_bv (                           -- new group BV per member per period
  member_id    BIGINT NOT NULL REFERENCES members(id),
  period_type  VARCHAR(5) NOT NULL CHECK (period_type IN ('DAY','WEEK','MONTH')),
  period_start DATE NOT NULL,
  left_bv      BIGINT NOT NULL DEFAULT 0,
  right_bv     BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (member_id, period_type, period_start)
);

CREATE TABLE closing_runs (
  id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  run_type     VARCHAR(10) NOT NULL CHECK (run_type IN ('DAILY','WEEKLY','MONTHLY')),
  period_start DATE NOT NULL,
  period_end   DATE NOT NULL,
  status       VARCHAR(10) NOT NULL CHECK (status IN ('RUNNING','DONE','FAILED')),
  settings     JSONB NOT NULL,                            -- rates used, for audit
  members_processed INT, total_amount NUMERIC(14,2),
  matched_bv BIGINT NOT NULL DEFAULT 0,
  capped_amount NUMERIC(14,2) NOT NULL DEFAULT 0,
  period_sales NUMERIC(14,2) NOT NULL DEFAULT 0,
  payout_overrun NUMERIC(14,2) NOT NULL DEFAULT 0,        -- paid above payout.limit_pct, taken off the next closing
  started_at   TIMESTAMPTZ, finished_at TIMESTAMPTZ,
  UNIQUE (run_type, period_start)
);

CREATE TABLE matching_closings (
  id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  run_id       BIGINT NOT NULL REFERENCES closing_runs(id),
  member_id    BIGINT NOT NULL REFERENCES members(id),
  new_left BIGINT NOT NULL, new_right BIGINT NOT NULL,
  left_bv  BIGINT NOT NULL, right_bv  BIGINT NOT NULL,    -- carry-in + new
  matched_bv BIGINT NOT NULL,
  carry_left BIGINT NOT NULL, carry_right BIGINT NOT NULL,
  match_percent NUMERIC(6,2) NOT NULL,                    -- rate used
  amount   NUMERIC(14,2) NOT NULL,                        -- after caps
  capped_amount NUMERIC(14,2) NOT NULL DEFAULT 0,         -- lost to the cap ("flush")
  UNIQUE (run_id, member_id)
);

CREATE TABLE ranks (                                      -- seeded from the PDF, admin-editable
  level        INT PRIMARY KEY,
  name         VARCHAR(40) NOT NULL UNIQUE,
  qualify_dp   NUMERIC(14,2),                             -- ranks 1 to 3 only
  self_bv      BIGINT NOT NULL,
  promo_bv     BIGINT NOT NULL,                           -- required on each side
  growth_bonus NUMERIC(14,2) NOT NULL,
  maint_bv     BIGINT NOT NULL,                           -- required on each side, per month
  maint_bonus  NUMERIC(14,2) NOT NULL,
  gift         VARCHAR(120) NOT NULL,
  gift_icon    VARCHAR(40)
);

CREATE TABLE member_ranks (                               -- achievements and their gifts
  id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  code         VARCHAR(12) NOT NULL UNIQUE,               -- RWD615
  member_id    BIGINT NOT NULL REFERENCES members(id),
  rank_level   INT NOT NULL REFERENCES ranks(level),
  achieved_at  TIMESTAMPTZ NOT NULL,
  gift         VARCHAR(120) NOT NULL,                     -- copied at the time
  delivery_status VARCHAR(10) NOT NULL DEFAULT 'PENDING' CHECK (delivery_status IN ('PENDING','DELIVERED')),
  delivered_at TIMESTAMPTZ,
  remark       VARCHAR(255),
  UNIQUE (member_id, rank_level)
);

CREATE TABLE incomes (
  id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  code         VARCHAR(14) NOT NULL UNIQUE,               -- INC5117
  member_id    BIGINT NOT NULL REFERENCES members(id),
  type         VARCHAR(20) NOT NULL CHECK (type IN
                 ('retail-profit','direct-referral','matching-bonus','rank-award','growth-bonus','bonanza','monthly-growth',
                  'leadership-bonus','repurchase-level','buyback-bonus','level-bonus','pool-bonus','royalty-bonus')),
  description  VARCHAR(255) NOT NULL,
  income_date  TIMESTAMPTZ NOT NULL,
  gross NUMERIC(14,2) NOT NULL, tds NUMERIC(14,2) NOT NULL,
  admin_charge NUMERIC(14,2) NOT NULL, net NUMERIC(14,2) NOT NULL,
  status       VARCHAR(10) NOT NULL DEFAULT 'UNPAID' CHECK (status IN ('UNPAID','PAID','CANCELLED')),
  matched_bv   BIGINT,
  source_member_id BIGINT REFERENCES members(id),         -- the buyer, for direct-referral
  base_bv      BIGINT,                                    -- BV the direct bonus was based on
  gift         VARCHAR(120),
  source_key   VARCHAR(80) NOT NULL UNIQUE,               -- e.g. MATCH:2026-12-14:AYU100245
  payout_run_id BIGINT
);
CREATE INDEX ix_incomes_member ON incomes(member_id, income_date DESC);
CREATE INDEX ix_incomes_unpaid ON incomes(member_id) WHERE status = 'UNPAID';

CREATE TABLE payout_runs (
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  released_by BIGINT NOT NULL REFERENCES users(id),
  released_at TIMESTAMPTZ NOT NULL,
  income_count INT NOT NULL, held_count INT NOT NULL, net_total NUMERIC(14,2) NOT NULL
);
ALTER TABLE incomes ADD FOREIGN KEY (payout_run_id) REFERENCES payout_runs(id);

CREATE TABLE activation_packages (
  code VARCHAR(20) PRIMARY KEY,                           -- starter, family, premium
  name VARCHAR(80) NOT NULL,
  amount NUMERIC(14,2) NOT NULL, bv BIGINT NOT NULL, pv NUMERIC(12,2) NOT NULL DEFAULT 0,
  direct_bonus NUMERIC(14,2) NOT NULL DEFAULT 0,          -- 0: direct.percent of the BV
  weekly_cap NUMERIC(14,2) NOT NULL DEFAULT 0,            -- 0: matching.weekly_cap
  active BOOLEAN NOT NULL DEFAULT TRUE
);
CREATE TABLE package_items (                              -- what one kit contains
  package_code VARCHAR(20) NOT NULL REFERENCES activation_packages(code),
  product_id BIGINT NOT NULL REFERENCES products(id),
  qty INT NOT NULL CHECK (qty > 0),
  PRIMARY KEY (package_code, product_id)
);
CREATE TABLE activation_items (                           -- copied at activation
  activation_id BIGINT NOT NULL REFERENCES activations(id),
  product_id BIGINT NOT NULL REFERENCES products(id),
  name VARCHAR(160) NOT NULL, qty INT NOT NULL CHECK (qty > 0),
  PRIMARY KEY (activation_id, product_id)
);

CREATE TABLE activations (
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  code VARCHAR(12) NOT NULL UNIQUE,                       -- ACT9056
  member_id BIGINT NOT NULL REFERENCES members(id),
  package_code VARCHAR(20) NOT NULL REFERENCES activation_packages(code),
  package_name VARCHAR(80) NOT NULL, amount NUMERIC(14,2) NOT NULL, bv BIGINT NOT NULL,
  mode VARCHAR(20) NOT NULL,                              -- Admin, Cash, UPI, Bank Transfer, Top-up wallet
  paid_by BIGINT REFERENCES members(id),
  activated_at TIMESTAMPTZ NOT NULL,
  delivery_status VARCHAR(12) NOT NULL DEFAULT 'PENDING' CHECK (delivery_status IN ('PENDING','DISPATCHED','DELIVERED')),
  delivered_at TIMESTAMPTZ
);

CREATE TABLE plan_settings (
  key VARCHAR(60) PRIMARY KEY,
  value VARCHAR(255) NOT NULL,
  updated_by BIGINT REFERENCES users(id)
);

CREATE TABLE setting_history (                            -- filled by a trigger on plan_settings
  key VARCHAR(60) NOT NULL REFERENCES plan_settings(key), -- plan.confirmed and matching.frequency only
  starts_on DATE NOT NULL,                                -- today, or next Monday for the frequency
  value VARCHAR(255) NOT NULL,
  PRIMARY KEY (key, starts_on)
);
```

**Why there is no closure table.** New members go to the far end of the chosen leg, so trees grow into long chains. A closure table (one row per ancestor and descendant) grows with the square of chain length: a 10,000-member chain needs about 50 million rows. Parent links with recursive queries stay small.

### 4.4 Catalog, cart and orders

```sql
CREATE TABLE categories (
  code VARCHAR(30) PRIMARY KEY,                           -- health-care
  name VARCHAR(60) NOT NULL, icon VARCHAR(40), tone VARCHAR(9),
  sort_order INT NOT NULL DEFAULT 0, active BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE products (
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  code VARCHAR(12) NOT NULL UNIQUE,                       -- p101
  sku  VARCHAR(40) NOT NULL UNIQUE,
  name VARCHAR(160) NOT NULL,
  category_code VARCHAR(30) NOT NULL REFERENCES categories(code),
  description TEXT NOT NULL DEFAULT '',
  size VARCHAR(30),
  mrp NUMERIC(14,2) NOT NULL CHECK (mrp > 0),
  dp  NUMERIC(14,2) NOT NULL CHECK (dp > 0),
  bv  BIGINT NOT NULL CHECK (bv >= 0),
  pv  NUMERIC(12,2) NOT NULL DEFAULT 0,
  hsn_code VARCHAR(8), gst_rate NUMERIC(5,2) NOT NULL DEFAULT 0,  -- prices include GST
  ingredients TEXT, usage_instructions TEXT, ayush_licence_no VARCHAR(60),
  image_file_id BIGINT REFERENCES stored_files(id),
  stock INT NOT NULL DEFAULT 0 CHECK (stock >= 0),        -- sellable: available minus reserved
  reorder_level INT NOT NULL DEFAULT 10,
  rating NUMERIC(2,1) NOT NULL DEFAULT 0,
  best_seller BOOLEAN NOT NULL DEFAULT FALSE,
  is_active BOOLEAN NOT NULL DEFAULT TRUE,
  version INT NOT NULL DEFAULT 0,                         -- optimistic lock
  CHECK (dp <= mrp)
);

CREATE TABLE product_batches (
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  product_id BIGINT NOT NULL REFERENCES products(id),
  batch_no VARCHAR(40) NOT NULL,
  mfg_date DATE, expiry_date DATE,                        -- null only for the opening batch
  received_qty  INT NOT NULL,
  available_qty INT NOT NULL CHECK (available_qty >= 0),  -- physically in stock
  reserved_qty  INT NOT NULL DEFAULT 0,                   -- held for unpaid orders
  cost_price NUMERIC(14,2),
  status VARCHAR(10) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','EXPIRED','RECALLED')),
  CHECK (reserved_qty BETWEEN 0 AND available_qty),
  UNIQUE (product_id, batch_no)
);

CREATE TABLE stock_movements (                            -- append-only
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  batch_id BIGINT NOT NULL REFERENCES product_batches(id),
  type VARCHAR(12) NOT NULL CHECK (type IN ('RECEIPT','SALE','RETURN','ADJUSTMENT','EXPIRY','RECALL')),
  qty INT NOT NULL,                                       -- signed
  ref VARCHAR(20), note VARCHAR(255), user_id BIGINT REFERENCES users(id)
);

CREATE TABLE carts (
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  member_id BIGINT NOT NULL UNIQUE REFERENCES members(id)
);
CREATE TABLE cart_items (
  cart_id BIGINT NOT NULL REFERENCES carts(id),
  product_id BIGINT NOT NULL REFERENCES products(id),
  qty INT NOT NULL CHECK (qty BETWEEN 1 AND 99),
  PRIMARY KEY (cart_id, product_id)
);

CREATE TABLE orders (
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  code VARCHAR(12) NOT NULL UNIQUE,                       -- ORD7102
  member_id BIGINT NOT NULL REFERENCES members(id),
  member_name VARCHAR(120) NOT NULL,
  order_type VARCHAR(10) NOT NULL DEFAULT 'REPURCHASE' CHECK (order_type IN ('REPURCHASE','RETAIL')),
  customer_name VARCHAR(120), customer_mobile VARCHAR(10), -- RETAIL only
  placed_at TIMESTAMPTZ NOT NULL,
  total_mrp NUMERIC(14,2) NOT NULL, total_dp NUMERIC(14,2) NOT NULL, total_bv BIGINT NOT NULL,
  total_pv NUMERIC(12,2) NOT NULL DEFAULT 0,
  payable NUMERIC(14,2) NOT NULL,                         -- DP total, or MRP total for RETAIL
  wallet_amount NUMERIC(14,2) NOT NULL DEFAULT 0,
  gateway_amount NUMERIC(14,2) NOT NULL DEFAULT 0,
  payment_method VARCHAR(20) NOT NULL CHECK (payment_method IN ('RAZORPAY','WALLET','WALLET_PLUS_RAZORPAY')),
  payment_mode VARCHAR(40) NOT NULL,                      -- display text, e.g. Wallet + UPI
  status VARCHAR(12) NOT NULL CHECK (status IN ('PENDING','CONFIRMED','SHIPPED','DELIVERED','CANCELLED')),
  payment_due_at TIMESTAMPTZ,                             -- PENDING orders expire at this time
  ship_address VARCHAR(500) NOT NULL, ship_state VARCHAR(80), ship_pincode VARCHAR(6),
  courier VARCHAR(80), tracking_no VARCHAR(80),
  cancel_reason VARCHAR(255),
  activated_member BOOLEAN NOT NULL DEFAULT FALSE,        -- this order activated the ID
  shopping_amount NUMERIC(14,2) NOT NULL DEFAULT 0,       -- from the shopping wallet
  CHECK (wallet_amount + shopping_amount + gateway_amount = payable)
);
CREATE INDEX ix_orders_member ON orders(member_id, placed_at DESC);

CREATE TABLE order_items (                                -- prices are copied, never joined
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  order_id BIGINT NOT NULL REFERENCES orders(id),
  product_id BIGINT NOT NULL REFERENCES products(id),
  name VARCHAR(160) NOT NULL, qty INT NOT NULL CHECK (qty > 0),
  mrp NUMERIC(14,2) NOT NULL, dp NUMERIC(14,2) NOT NULL, bv BIGINT NOT NULL,
  pv NUMERIC(12,2) NOT NULL DEFAULT 0, hsn_code VARCHAR(8), gst_rate NUMERIC(5,2) NOT NULL,
  UNIQUE (order_id, product_id)
);
CREATE TABLE order_item_batches (
  order_item_id BIGINT NOT NULL REFERENCES order_items(id),
  batch_id BIGINT NOT NULL REFERENCES product_batches(id),
  qty INT NOT NULL,
  PRIMARY KEY (order_item_id, batch_id)
);
CREATE TABLE order_status_history (
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  order_id BIGINT NOT NULL REFERENCES orders(id),
  from_status VARCHAR(12), to_status VARCHAR(12) NOT NULL,
  changed_by BIGINT REFERENCES users(id), note VARCHAR(255), changed_at TIMESTAMPTZ NOT NULL
);
CREATE TABLE invoice_counters (                           -- a sequence would leave gaps
  financial_year VARCHAR(5) PRIMARY KEY,                  -- 26-27
  last_number INT NOT NULL
);
CREATE TABLE invoices (
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  invoice_no VARCHAR(16) NOT NULL UNIQUE,                 -- AYU/26-27/000123
  order_id BIGINT NOT NULL UNIQUE REFERENCES orders(id),
  issued_at TIMESTAMPTZ NOT NULL,
  taxable NUMERIC(14,2) NOT NULL, cgst NUMERIC(14,2) NOT NULL, sgst NUMERIC(14,2) NOT NULL,
  igst NUMERIC(14,2) NOT NULL, total NUMERIC(14,2) NOT NULL,
  snapshot JSONB NOT NULL                                 -- seller, buyer and lines as issued
);
```

### 4.5 Payments and wallets

```sql
CREATE TABLE payments (                                   -- one row per Razorpay order
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  order_id BIGINT NOT NULL UNIQUE REFERENCES orders(id),
  razorpay_order_id   VARCHAR(80) UNIQUE,                 -- null until Razorpay answers
  razorpay_payment_id VARCHAR(80) UNIQUE,
  razorpay_signature  VARCHAR(128),                       -- null when the webhook confirmed it
  method VARCHAR(12) CHECK (method IN ('CARD','UPI','NETBANKING')),  -- known after payment
  amount_paise BIGINT NOT NULL CHECK (amount_paise >= 100),
  currency CHAR(3) NOT NULL DEFAULT 'INR',
  status VARCHAR(15) NOT NULL CHECK (status IN ('CREATED','CAPTURED','EXPIRED','REFUND_PENDING','REFUNDED')),
  confirmed_by VARCHAR(10) CHECK (confirmed_by IN ('VERIFY','WEBHOOK','POLL')),
  is_mock BOOLEAN NOT NULL DEFAULT FALSE,
  last_failure VARCHAR(255),                              -- a failed attempt can be retried
  captured_at TIMESTAMPTZ,
  razorpay_refund_id VARCHAR(80) UNIQUE, refunded_at TIMESTAMPTZ
);
CREATE TABLE payment_events (                             -- every webhook; blocks duplicates
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  event_id VARCHAR(100) NOT NULL UNIQUE,                  -- X-Razorpay-Event-Id
  event_type VARCHAR(60) NOT NULL,                        -- payment.captured
  payload JSONB NOT NULL,
  received_at TIMESTAMPTZ NOT NULL, processed_at TIMESTAMPTZ
);

CREATE TABLE wallets (
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  member_id BIGINT NOT NULL REFERENCES members(id),
  type VARCHAR(8) NOT NULL CHECK (type IN ('INCOME','TOPUP','SHOPPING')),
  balance NUMERIC(14,2) NOT NULL DEFAULT 0 CHECK (balance >= 0),
  UNIQUE (member_id, type)
);
CREATE TABLE wallet_entries (                             -- append-only ledger
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  code VARCHAR(14) NOT NULL UNIQUE,                       -- TXN44 or TOP6
  wallet_id BIGINT NOT NULL REFERENCES wallets(id),
  type VARCHAR(6) NOT NULL CHECK (type IN ('CREDIT','DEBIT')),
  amount NUMERIC(14,2) NOT NULL CHECK (amount > 0),
  balance_after NUMERIC(14,2) NOT NULL,
  source VARCHAR(30) NOT NULL, ref VARCHAR(20) NOT NULL,
  description VARCHAR(255) NOT NULL, entry_date TIMESTAMPTZ NOT NULL,
  UNIQUE (wallet_id, source, ref, type)                   -- the same event cannot post twice
);
CREATE INDEX ix_wallet_entries ON wallet_entries(wallet_id, id DESC);

CREATE TABLE fund_requests (
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  code VARCHAR(12) NOT NULL UNIQUE,                       -- FR2204
  member_id BIGINT NOT NULL REFERENCES members(id),
  amount NUMERIC(14,2) NOT NULL CHECK (amount >= 100),
  mode VARCHAR(6) NOT NULL CHECK (mode IN ('UPI','NEFT','IMPS','RTGS')),
  utr VARCHAR(60) NOT NULL, receipt_file_id BIGINT REFERENCES stored_files(id),
  status VARCHAR(10) NOT NULL CHECK (status IN ('PENDING','APPROVED','REJECTED')),
  requested_at TIMESTAMPTZ NOT NULL, remark VARCHAR(255),
  reviewed_by BIGINT REFERENCES users(id), reviewed_at TIMESTAMPTZ
);
CREATE UNIQUE INDEX ux_fund_utr ON fund_requests(utr) WHERE status <> 'REJECTED';

CREATE TABLE fund_transfers (
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  code VARCHAR(12) NOT NULL UNIQUE,                       -- TRF881
  from_member_id BIGINT NOT NULL REFERENCES members(id),
  to_member_id BIGINT NOT NULL REFERENCES members(id),
  amount NUMERIC(14,2) NOT NULL CHECK (amount > 0),
  remark VARCHAR(255), transferred_at TIMESTAMPTZ NOT NULL,
  CHECK (from_member_id <> to_member_id)
);
CREATE TABLE wallet_conversions (                         -- income wallet to top-up wallet
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  code VARCHAR(12) NOT NULL UNIQUE,                       -- CNV401
  member_id BIGINT NOT NULL REFERENCES members(id),
  amount NUMERIC(14,2) NOT NULL CHECK (amount > 0), converted_at TIMESTAMPTZ NOT NULL
);
CREATE TABLE withdrawals (
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  code VARCHAR(12) NOT NULL UNIQUE,                       -- WDR3306
  member_id BIGINT NOT NULL REFERENCES members(id),
  amount NUMERIC(14,2) NOT NULL CHECK (amount > 0),
  charges NUMERIC(14,2) NOT NULL, net NUMERIC(14,2) NOT NULL,
  bank_snapshot JSONB NOT NULL,                           -- account at the time (number encrypted)
  status VARCHAR(10) NOT NULL CHECK (status IN ('PENDING','APPROVED','REJECTED')),
  requested_at TIMESTAMPTZ NOT NULL, processed_at TIMESTAMPTZ,
  utr VARCHAR(60), remark VARCHAR(255), reviewed_by BIGINT REFERENCES users(id)
);
```

### 4.6 Masters, support and audit

```sql
CREATE TABLE countries (code VARCHAR(12) PRIMARY KEY, name VARCHAR(80) NOT NULL UNIQUE, dial_code VARCHAR(6), active BOOLEAN NOT NULL DEFAULT TRUE);
CREATE TABLE states (code VARCHAR(12) PRIMARY KEY, name VARCHAR(80) NOT NULL, country_code VARCHAR(12) NOT NULL REFERENCES countries(code), active BOOLEAN NOT NULL DEFAULT TRUE, UNIQUE (country_code, name));
CREATE TABLE cities (code VARCHAR(12) PRIMARY KEY, name VARCHAR(80) NOT NULL, state_code VARCHAR(12) NOT NULL REFERENCES states(code), active BOOLEAN NOT NULL DEFAULT TRUE, UNIQUE (state_code, name));
CREATE TABLE company_banks (
  code VARCHAR(12) PRIMARY KEY, bank_name VARCHAR(120) NOT NULL, account_name VARCHAR(120) NOT NULL,
  account_number VARCHAR(18) NOT NULL, ifsc VARCHAR(11) NOT NULL, branch VARCHAR(160), upi VARCHAR(80),
  active BOOLEAN NOT NULL DEFAULT TRUE
);
CREATE TABLE support_tickets (
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY, code VARCHAR(12) NOT NULL UNIQUE,  -- TKT1077
  member_id BIGINT NOT NULL REFERENCES members(id),
  kind VARCHAR(12) NOT NULL CHECK (kind IN ('COMPLAINT','SUGGESTION')),
  subject VARCHAR(160) NOT NULL, message TEXT NOT NULL,
  status VARCHAR(10) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN','RESOLVED')),
  reply TEXT, replied_by BIGINT REFERENCES users(id), replied_at TIMESTAMPTZ
);
CREATE TABLE enquiries (
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY, code VARCHAR(12) NOT NULL UNIQUE,  -- ENQ3001
  name VARCHAR(120) NOT NULL, email VARCHAR(160) NOT NULL, mobile VARCHAR(10) NOT NULL,
  subject VARCHAR(160) NOT NULL, message TEXT NOT NULL,
  status VARCHAR(10) NOT NULL DEFAULT 'OPEN', reply TEXT
);
CREATE TABLE audit_log (                                  -- every admin write
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  user_id BIGINT NOT NULL REFERENCES users(id), action VARCHAR(60) NOT NULL,
  entity VARCHAR(40) NOT NULL, entity_ref VARCHAR(40) NOT NULL,
  before_data JSONB, after_data JSONB, ip VARCHAR(45), at TIMESTAMPTZ NOT NULL
);
CREATE TABLE idempotency_keys (
  user_id BIGINT NOT NULL REFERENCES users(id), key VARCHAR(80) NOT NULL,
  request_hash CHAR(64) NOT NULL, response_status INT, response_body JSONB, expires_at TIMESTAMPTZ NOT NULL,
  PRIMARY KEY (user_id, key)
);
```

---

## 5. Business rules

### 5.1 Joining and placement

1. A visitor submits a **join request**. This creates no login.
2. The admin approves it (or adds a member directly). The system creates the member, places them in the tree and issues a temporary password, shown once.
3. **Sponsor and parent are different.** The *sponsor* referred the member. The *parent* is the member directly above them in the binary tree.
4. **Placement with spillover:** see below.
5. With no sponsor, the member becomes the top of a new tree.
6. All ancestors' `left_count` or `right_count` rises by one.

**Spillover.** The new member always joins the leg they chose, `LEFT` or `RIGHT`:

- If the sponsor's slot on that side is free, the sponsor becomes the parent.
- If it is taken, follow the *same* side down to the last member, and place the new member there (the extreme left or extreme right position).

```sql
WITH RECURSIVE leg AS (
  SELECT id, 0 AS steps FROM members WHERE id = :sponsor
  UNION ALL
  SELECT c.id, leg.steps + 1 FROM leg JOIN members c ON c.parent_id = leg.id AND c.position = :side
)
SELECT id AS parent_id FROM leg ORDER BY steps DESC LIMIT 1;
```

*Example:* A sponsors B on the left, then sponsors C, also on the left. C is placed under B, on B's left. C has `sponsorId = A` and `parentId = B`. A still earns the direct referral bonus on C's purchases, and C's BV counts in the left leg of both B and A.

`position` is stored as `LEFT` / `RIGHT` and sent in JSON as `"left"` / `"right"`, because the existing screens compare against lower-case values.

Referral links are `/register?sponsor=AYU100245&position=left`. The member code is the referral code.

Placement and BV posting both take one PostgreSQL advisory lock (`pg_advisory_xact_lock`), so two approvals cannot claim the same slot. The unique index on `(parent_id, position)` is a second safeguard.

### 5.2 BV and PV

- **BV drives everything**: matching, direct referral, ranks and maintenance.
- Each member has four running totals: `leftBv` and `rightBv` (lifetime), and `carryForwardLeftBv` and `carryForwardRightBv` (unmatched after the last closing).
- **PV** is stored on products and packages and totalled on orders, because you asked for it and the demo screens show it. Only the level, pool and royalty bonuses use the PV of packages (5.14).
- BV is posted when an order is **paid** or an ID is **activated**. It is reversed when an order is cancelled.
- **Ranks count an order only from its delivery**, in separate `rank_` totals. See [5.6](#56-ranks).

Posting BV for a member, in the same transaction that confirms the order:

1. Insert a `bv_entries` row.
2. Add the BV to the buyer's `self_bv`, and for orders the DP to `self_dp`.
3. Add the BV to the correct side of every ancestor, in lifetime, day and week totals.

```sql
WITH RECURSIVE up AS (
  SELECT parent_id AS id, position AS leg FROM members WHERE id = :buyer AND parent_id IS NOT NULL
  UNION ALL
  SELECT p.parent_id, p.position FROM up JOIN members p ON p.id = up.id WHERE p.parent_id IS NOT NULL
)
UPDATE members m
   SET left_bv  = m.left_bv  + CASE WHEN up.leg = 'LEFT'  THEN :bv ELSE 0 END,
       right_bv = m.right_bv + CASE WHEN up.leg = 'RIGHT' THEN :bv ELSE 0 END
  FROM up WHERE m.id = up.id;
```

When the order is **delivered**, or at once for an activation:

1. Add the same amounts to the `rank_` totals of the buyer and every ancestor, and to the ancestors' month totals.
2. Check rank promotion for the buyer and those ancestors.

### 5.3 Incentives

| Incentive (`type`) | Rule | When |
| --- | --- | --- |
| Retail Profit (`retail-profit`) | (MRP − DP) × quantity, on `RETAIL` orders only | On delivery |
| Direct Referral Bonus (`direct-referral`) | `direct.percent` of the purchase's BV, to the buyer's **sponsor** | Order delivered, or ID activated |
| Weekly Matching Bonus (`matching-bonus`) | See 5.4 | Weekly closing (or daily, if configured) |
| Rank Achievement Award (`rank-award`) | The rank's gift; a zero-value income row plus a reward to deliver | On promotion |
| One Time Growth Bonus (`growth-bonus`) | The rank's `growth_bonus`, once per rank | On promotion |
| AYUVEXA Bonanza (`bonanza`) | Amount entered by the admin for an offer or contest | Manual |
| Monthly Growth Bonus (`monthly-growth`) | The current rank's `maint_bonus`, if maintained | Monthly closing |

Six more types are described in [5.14](#514-additions-from-the-my-veda-presentation).

**Direct referral bonus**

```
bonus = round(purchase BV × direct.percent / 100)
```

*Example:* C buys a product with 220 BV. At 5%, sponsor A earns ₹11 before deductions.

- It goes to the sponsor, not the placement parent, and only one level up.
- It applies to every purchase by a directly sponsored member, not just the first.
- The sponsor must be active at that moment. If the sponsor is the company, nothing is paid.
- For orders it is paid on **delivery**. Orders can still be cancelled before then, so this avoids having to take a bonus back.

**Deductions on every income**, each rounded half-up to a whole rupee as the frontend does:

```
tds         = round(gross × 0.02)
adminCharge = round(gross × 0.05)
net         = gross − tds − adminCharge
```

If the member has no PAN on file, tax law generally requires a higher TDS rate. The setting `income.tds_rate_no_pan` covers this. Ask your accountant to confirm both rates and any threshold.

**Income lifecycle:** `unpaid` when calculated, then `paid` when the admin releases payouts, which credits `net` to the income wallet. Members with a payout or withdrawal block are **on hold**: their income stays unpaid until the block is lifted.

### 5.4 Pair-matching engine

The closing period is set by `matching.frequency`. The default is `WEEKLY` (Monday to Sunday, IST), as in the PDF; `DAILY` is also supported. For each active member:

```
left     = carryForwardLeftBv  + new left BV this period
right    = carryForwardRightBv + new right BV this period
matched  = max(0, min(left, right))
bonus    = round(matched × matching.percent / 100)
payable  = bonus limited by the caps below

carryForwardLeftBv  = left  − matched
carryForwardRightBv = right − matched
```

**Caps**

| Setting | Applies |
| --- | --- |
| `matching.daily_cap` | Per member per day, when the frequency is `DAILY` |
| `matching.weekly_cap` | Per member per week, in both modes; in `DAILY` mode it limits the week's running total |
| `matching.company_cap_pct` | All members together, as a share of the period's sales; bonuses scale down equally |

BV that was matched but exceeded a cap is **flushed**: it is used up and not carried forward. The lost amount is saved in `capped_amount`. Only *unmatched* BV carries forward.

| Example (100%, weekly cap ₹5,000) | Left | Right | Matched | Bonus | Paid | Carry left | Carry right |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Normal week | 100 | 700 | 100 | ₹100 | ₹100 | 0 | 600 |
| Next week adds 900 left, 200 right | 900 | 800 | 800 | ₹800 | ₹800 | 100 | 0 |
| Capped week | 8,000 | 6,500 | 6,500 | ₹6,500 | ₹5,000 | 1,500 | 0 |

- **Inactive members** earn nothing; their BV is added to their carry-forward. The first closing after activation matches all of it, within the caps.
- **Company cap:** the period's sales are orders at DP, less cancellations, plus joining packages. Bonuses are rounded down to whole rupees so the total stays within the limit.
- **Cancelled orders** post negative BV in the current period. This can make new BV, or a carry-forward, negative. Later sales then recover a bonus that was already paid.
- **Safe to re-run:** a run is unique per period, and each income has a unique `source_key`.
- **Changing frequency** takes effect from the next Monday, so no period is counted twice.
- **In order:** a period can only be closed after every earlier one, because it needs their carry-forward.
- **Safety switch:** while `plan.confirmed` is `false`, closings only produce a preview and no matching, direct referral or monthly growth income is created. Retail profit and rank rewards are not affected. BV from before the period in which it is switched on is never matched. It must be set to `true`, with the client's approved figures, before the first live order.

### 5.5 Matching bonus solvency

One sale adds its BV to **every** ancestor. A balanced tree pays matching at each level, so total cost grows with depth:

```
cost per balanced level, as a share of DP = matching.percent × (BV ÷ DP) ÷ 2
```

The division by 2 is because each match uses one left BV and one right BV. Catalogue products average 0.50 BV per ₹1 of DP; the starter kit is 0.20.

| Balanced levels above a sale | Products at 100% | Products at 10% | Starter kit at 100% |
| --- | --- | --- | --- |
| 1 | 25% of DP | 2.5% | 10% |
| 4 | **100%** | 10% | 40% |
| 10 | 250% | 25% | **100%** |

The direct referral bonus adds a one-time 2.5% of DP (5% of BV on products). Rank bonuses, product cost and GST come on top.

Real trees are unbalanced, so actual cost will be lower. The weekly cap limits what one member can earn, but not the total across many small earners. Only a lower `matching.percent` or `matching.company_cap_pct` does that. Recommendation: ask the client for a percentage near 10%, and set the company cap as well.

### 5.6 Ranks

Ranks are seeded from the PDF. BV figures are required on **each** side.

| Level | Rank | Self DP | Self BV | Promotion BV | Growth bonus ₹ | Monthly BV | Monthly bonus ₹ | Gift |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 1 | AYU-Spark | 2,500 | 500 | 7,000 | 1,000 | 1,500 | 1,000 | Coffee Mug |
| 2 | AYU-Crystel | 5,000 | 1,000 | 15,000 | 2,500 | 4,500 | 2,500 | T-Shirt |
| 3 | AYU-Pearl | 10,000 | 1,500 | 50,000 | 5,000 | 12,500 | 5,000 | Company Bag |
| 4 | AYU-Gold | – | 2,500 | 90,000 | 10,000 | 25,000 | 10,000 | Suit Length |
| 5 | AYU-Elite | – | 3,000 | 1.8 lakh | 20,000 | 50,000 | 20,000 | Mixer Grinder |
| 6 | AYU-Imperial | – | 4,000 | 4.5 lakh | 40,000 | 1 lakh | 40,000 | Water Heater |
| 7 | AYU-Master | – | 4,000 | 9 lakh | 1 lakh | 2.5 lakh | 1 lakh | Water Purifier |
| 8 | AYU-Legend | – | 4,000 | 20 lakh | 2 lakh | 5.5 lakh | 2 lakh | Refrigerator |
| 9 | AYU-Emperor | – | 4,500 | 50 lakh | 4 lakh | 12.5 lakh | 4 lakh | Air Conditioner |
| 10 | AYU-Grand Master | – | 5,000 | 1 crore | 8 lakh | 27 lakh | 8 lakh | Trip 2N/3D (Gangtok) |
| 11 | AYU-Amrit | – | 5,000 | 3 crore | 15 lakh | 80 lakh | 15 lakh | Trip 2N/3D (Goa) |
| 12 | AYU-Shakti | – | 5,000 | 6 crore | 30 lakh | 1.9 crore | 30 lakh | Trip 2N/3D (Nepal) |
| 13 | AYU-Tejas | – | 5,000 | 10 crore | 50 lakh | 3.85 crore | 50 lakh | Trip 2N/3D (Thailand) |
| 14 | AYU-Ojas | – | 5,000 | 20 crore | 1 crore | 7.6 crore | 1 crore | Trip 3N/4D (New York) with couple |
| 15 | AYU-Agni | – | 5,000 | 40 crore | 2 crore | 15.5 crore | 2 crore | Trip 4N/5D (Dubai) with couple |

- **Promotion** uses lifetime totals: self DP, self BV, left BV and right BV must all reach the rank's values.
- **Only delivered orders count**, for the member's own purchases and the team's. Until delivery an order can be cancelled for a full refund, but a rank and its bonuses are never taken back. Activations cannot be cancelled and count at once. Matching still counts an order when it is paid, because a cancellation is recovered from later BV.
- Ranks are awarded in order. A member who qualifies for two at once receives both sets of rewards.
- **A rank is never lost.**
- **Maintenance** checks one calendar month's new BV on both sides (an order counts in the month it is delivered), against the rank held **when the month began**. The first check therefore covers the first full month after promotion, and a member promoted mid-month is still paid for the old rank that month. The member must be active. (The mock approximates a month as the last four weekly closings.)
- The bonus is for that rank only. Missing its target pays nothing, even if a lower rank's target was met.

### 5.7 Activation

- A free ID becomes active through a **package** (paid from a top-up wallet, or recorded by the admin) or a **paid order** (decision 7).
- A member can activate their own ID or any ID in their downline.
- Activation debits the payer's top-up wallet, sets the ID active, posts the package BV and creates a kit delivery.
- An already active ID returns `409`. This includes an ID that a product order activated: it cannot buy a package afterwards.
- Packages can be changed or switched off at any time. Each activation keeps the name, price and BV it was sold with.
- A package can list its **contents**. They are taken from product stock at activation, from the batch that expires first; if one is out of stock, nothing is activated or charged. A package without contents takes no stock.
- Not covered yet: no GST invoice is issued for a package. Ask the accountant whether packages need one.

### 5.8 Wallets

| | Income wallet | Top-up wallet | Shopping wallet |
| --- | --- | --- | --- |
| Money in | Released incomes, refunds | Approved fund requests, transfers in, income conversions | A share of the released team bonuses (5.14), refunds |
| Money out | Withdrawals, product orders, conversions | ID activations, transfers out | Part of the member's own orders. It cannot be withdrawn or transferred. |

- Every change locks the wallet row, checks the balance, writes a ledger entry and updates the balance in one transaction. When two wallets are involved, lock the lower ID first.
- Ledger entries are never edited or deleted. Mistakes are corrected with an opposite entry.
- **Amounts must be greater than zero.** The mock accepts a transfer of −100, which would move money *from* the receiver. The backend must reject this.
- A nightly job checks that each balance equals the sum of its ledger.

**Ledger `source` values:** the incentive types, `opening`, `withdrawal`, `order`, `conversion`, `fund-request`, `transfer`, `activation`, plus three new ones: `withdrawal-reversal`, `order-refund`, `adjustment`.

**Withdrawals**

1. The member requests at least ₹100. KYC must be approved, a bank account must exist, and the balance must cover it.
2. The full amount is debited immediately. `charges = round(amount × 0.05)`, `net = amount − charges`.
3. The admin **approves** after paying the bank transfer and enters its UTR, or **rejects** with a remark. Rejection credits the full amount back.
4. Only a `pending` request can be reviewed.

### 5.9 Orders

```mermaid
stateDiagram-v2
  [*] --> PENDING: Razorpay or split
  [*] --> CONFIRMED: wallet only
  PENDING --> CONFIRMED: verify or webhook
  PENDING --> CANCELLED: 15 min timeout
  CONFIRMED --> SHIPPED
  CONFIRMED --> CANCELLED: refund
  SHIPPED --> DELIVERED
  SHIPPED --> CANCELLED: refund, admin only
  DELIVERED --> [*]
  CANCELLED --> [*]
```

The frontend has no "confirmed" status, so names are translated:

| Database | JSON `status` | Notes |
| --- | --- | --- |
| `PENDING` | `pending` | Awaiting payment. Hidden from order lists unless `includePending=true`, because the UI has no tab for it |
| `CONFIRMED` | `processing` | |
| `SHIPPED` | `shipped` | |
| `DELIVERED` | `delivered` | Final |
| `CANCELLED` | `cancelled` | Final |

**On creating an order:** prices are read from the database, never from the request. Stock is **reserved** from the batch that expires first, skipping expired batches, so two people cannot pay for the last item. The wallet part is debited.

**On delivery:** the order starts to count for ranks, and retail profit and the direct referral bonus are paid.

**On confirmation:** reserved stock is **deducted**, BV is propagated up the tree, the ID is activated if applicable, the invoice is issued, and ordered items leave the cart.

**On cancellation:** stock returns to its batches, BV is reversed, the wallet part is credited back and the gateway part is refunded to its original source. If this order had activated the ID and nothing else qualifies it, the ID becomes inactive. A member can cancel until the order ships.

**Credit notes.** GST rules expect a credit note when an invoiced order is cancelled. The system keeps the invoice and records the cancellation, but does not issue a credit note yet. Agree the format with the accountant.

**Returns after delivery** are not covered by any screen. Direct selling rules require a refund policy, so agree one before launch.

### 5.10 Payments (Razorpay and MLM wallet)

| `paymentMethod` | Wallet part | Razorpay part | `paymentMode` shown in the UI |
| --- | --- | --- | --- |
| `WALLET` | Full amount | – | `Wallet` |
| `RAZORPAY` | – | Full amount | `UPI`, `Card` or `Netbanking` |
| `WALLET_PLUS_RAZORPAY` | `walletAmount` | The rest | `Wallet + UPI`, `Wallet + Card` or `Wallet + Netbanking` |

- "Wallet" is the member's **income wallet**. The top-up wallet is only for activations.
- If `walletAmount` is omitted for a split payment, the whole wallet balance is used. The Razorpay part must be at least ₹1.
- The Razorpay method is not known until the customer pays, so `paymentMode` reads `Razorpay` or `Wallet + Razorpay` until then.
- Razorpay's checkout is limited to cards, UPI and netbanking. Its own third-party "wallet" option is switched off to avoid confusion with the MLM wallet.

```mermaid
sequenceDiagram
  participant B as Browser
  participant S as Server
  participant R as Razorpay
  B->>S: 1. POST /payments/create-order
  S->>S: Save PENDING order, reserve stock, debit wallet part
  S->>R: Create Razorpay order
  R-->>S: razorpayOrderId
  S-->>B: razorpayOrderId, amount, currency, keyId
  B->>R: Checkout: card, UPI or netbanking
  R-->>B: payment ID and signature
  B->>S: 2. POST /payments/verify
  S->>S: Check HMAC, confirm order
  R->>S: 3. POST /payments/webhook
  S->>S: Check HMAC, confirm if not already done
```

**Step 1, create-order.** The local order is committed before Razorpay is called, so no database lock is held during the network call. If the call fails, the order is cancelled, stock and wallet money are released, and the response is `502`. `WALLET` orders skip Razorpay and are confirmed at once.

**Step 2, verify**

1. Find the payment by `razorpay_order_id`. It must belong to the caller.
2. Calculate `HMAC-SHA256(razorpay_order_id + "|" + razorpay_payment_id, key secret)` in hex. Compare it with `razorpay_signature` in constant time.
3. Fetch the payment from Razorpay. Check that the order ID, amount and currency match, and that it is captured; capture it if it is only authorised. A valid signature alone does not prove that the money was captured.
4. Run the **confirm step**.

**Step 3, webhook**

1. Calculate `HMAC-SHA256(raw request body, webhook secret)` and compare it with `X-Razorpay-Signature`. Use the raw bytes, not re-serialised JSON. The webhook secret is different from the key secret.
2. Save the event by `X-Razorpay-Event-Id`. If it was already processed, return `200` and stop.
3. Act on the event:

| Event | Action |
| --- | --- |
| `payment.captured`, `order.paid` | Run the confirm step |
| `payment.failed` | Record the reason. The order stays pending, because the customer may retry in the same checkout. |
| `refund.processed` | Mark the refund complete |
| Anything else | Store and ignore |

**Confirm step**, shared by verify, the webhook and the expiry job, in one transaction:

1. Lock the order row.
2. Already confirmed: return it unchanged. This is what makes simultaneous calls safe.
3. Already cancelled (paid too late): refund the payment.
4. Otherwise mark the payment captured and the order `CONFIRMED`, deduct stock, propagate BV, activate the ID if applicable, issue the invoice and clear those cart items.

**Refunds.** The wallet part returns to the income wallet; the Razorpay part returns to the original card, bank or UPI account. The payment is first marked `REFUND_PENDING` in the transaction that cancels the order, and Razorpay is called afterwards with a fixed `X-Refund-Idempotency` key. If that fails, the `payments` job repeats it, and Razorpay still pays only once.

**A batch recalled between ordering and paying** is not shipped: the order is cancelled and the payment refunded.

**Mock mode** (`RAZORPAY_MOCK=true`; refused when real keys are set). `create-order` returns a made-up `razorpayOrderId`, `"mock": true`, and a ready-made `mockPayment` signed with a development secret. The browser sends that to `verify` instead of opening the checkout, so the same signature and confirmation code runs.

### 5.11 KYC

Accepted files: JPG, PNG or PDF, up to 2 MB, checked by content as well as extension. An approved document cannot be replaced.

A member's overall `kycStatus` is the first match:

1. Any document pending: `pending`
2. Any document rejected: `rejected`
3. All three approved: `approved`
4. One or two approved, the rest not uploaded: `partial`
5. Otherwise: `not_uploaded`

**Screens.** The admin approves or rejects each document separately (`documentId` in the request), and sees all three with their status, including those not uploaded yet. The member's Upload KYC page lists what is still to upload, to upload again, and waiting for approval.

The admin's **Approved** tab lists `approved` and `partial` members, and shows the status of each document. With `withdrawal.kyc_policy` set to `ALL`, a `partial` member cannot withdraw yet.

Ask members for a **masked Aadhaar** (last four digits visible). Files are stored privately, and each admin view is written to the audit log.

### 5.12 Settings

| Key | Default | Meaning |
| --- | --- | --- |
| `plan.confirmed` | `false` | Safety switch, see 5.4. Development seed data sets it to `true`. |
| `matching.percent` | 100 | Percent of matched BV paid, at ₹1 per BV. **Placeholder** |
| `matching.frequency` | `WEEKLY` | `WEEKLY` or `DAILY` |
| `matching.daily_cap` | none | ₹ per member per day |
| `matching.weekly_cap` | 5000 | ₹ per member per week. **Placeholder** |
| `matching.company_cap_pct` | none | Percent of the period's sales |
| `direct.percent` | 5 | Percent of the purchase's BV. **Placeholder** |
| `direct.on_activation` | `true` | Also pay on activation packages |
| `payout.limit_pct` | none | Most that is paid out, in percent of sales. **Set it before going live** |
| `leadership.percent` | 10 | Percent of the directs' matching bonus |
| `repurchase.level_pct`, `repurchase.levels` | 50, 10 | Percent of the amount redeemed from the shopping wallet, and the number of sponsors who share it |
| `buyback.first_pct`, `buyback.next_pct` | 50, 25 | Percent of a repurchase's BV for the sponsor, and shared by sponsors 2 to 5 |
| `level.enabled`, `level.percents` | `false`, `[100, 50, 25, 50, 25, 25, 25, 25, 50]` | Percent of the package's PV for sponsors 2 to 10 |
| `pool.enabled`, `pool.percent`, `pool.cap_multiple` | `false`, 150, 25 | Global Activation Bonus; a member can receive 25 × their own PV in total |
| `royalty.enabled` | `false` | Leadership Royalty |
| `royalty.star_directs`, `royalty.star_percent` | 10, 25 | |
| `royalty.crown_directs`, `royalty.crown_percent` | 20, 50 | |
| `shopping.max_order_pct` | 50 | Most of an order's DP that the shopping wallet can pay |
| `shopping.income_share_pct` | 10 | Percent of the released team bonuses that goes to the shopping wallet |
| `income.tds_rate` | 0.02 | |
| `income.tds_rate_no_pan` | 0.02 | Raise after tax advice |
| `income.admin_rate` | 0.05 | |
| `withdrawal.min` | 100 | ₹ |
| `withdrawal.charge_rate` | 0.05 | |
| `withdrawal.kyc_policy` | `ALL` | `ALL` or `ANY` |
| `activation.min_order_dp` | 0 | Smallest order that activates an ID |
| `order.payment_timeout_minutes` | 15 | |
| `fund_request.min` | 100 | ₹ |

### 5.13 Scheduled jobs (IST)

Google Cloud Scheduler starts the jobs. Its free allowance is **3 jobs per billing account**, counted by job, not by how often each one runs. All tasks are therefore grouped into **2 jobs**. Do not add a scheduler job per task.

| Scheduler job | Schedule (`Asia/Kolkata`) | Calls | Tasks, in order |
| --- | --- | --- | --- |
| `payments` | `*/5 * * * *` | `POST /internal/jobs/payments` | For orders past the time limit, ask Razorpay whether they were paid. Confirm if so; otherwise cancel and release stock and wallet money. Then send refunds that are still waiting. |
| `nightly` | `30 0 * * *` | `POST /internal/jobs/nightly` | 1. Remove expired batches from sale. 2. Matching closing, if a period has ended. 3. Monthly closing, if a month has ended. 4. Compare wallet balances with ledgers. |

- **The code decides what is due.** `nightly` runs every day, but the weekly closing only does work after a Sunday ends, and the monthly closing after a month ends.
- **Catch-up:** each run processes every ended period without a completed closing, oldest first, because each carry-forward depends on the one before. It never goes back before the period in which `plan.confirmed` was switched on.
- **One failed task does not stop the others**, except that the monthly closing waits for matching. If any task fails, the response is `500` and an error is logged.
- **No double runs:** a database lock allows one run of each job at a time. A second call returns `200` and does nothing.
- **Timing:** an unpaid order is cancelled 15 to 20 minutes after it was created.

**Security.** Cloud Scheduler sends a Google-signed OIDC token. The application checks its signature, audience and service account email, and answers `401` otherwise. Member and admin tokens are not accepted here.

| Environment variable | Values |
| --- | --- |
| `JOBS_TRIGGER` | Required. `http` (Cloud Run, called by Cloud Scheduler) or `spring` (`@Scheduled`, for local use or an always-on virtual machine). Never both. |
| `JOBS_OIDC_AUDIENCE`, `JOBS_SERVICE_ACCOUNT` | Required when the trigger is `http` |

Both endpoints return a short report. `count` is how many items the task dealt with. For the two closings it is the number of periods closed, usually 0. While a matching closing has failed, `monthly-closing` waits and reports 0.

```json
{ "job": "nightly", "status": "done", "tasks": [ { "name": "expired-batches", "status": "done", "count": 2 }, { "name": "matching-closing", "status": "done", "count": 1 }, { "name": "monthly-closing", "status": "done", "count": 0 }, { "name": "wallet-check", "status": "done", "count": 4120 } ] }
```

---

### 5.14 Additions from the "My Veda" presentation

The Ayuvexa PDF stays the plan: its ranks, growth bonuses, bonanza, retail profit and weekly matching are unchanged. The client's second presentation fills its gaps and adds the bonuses below. As with every other bonus, nothing is paid before `plan.confirmed`.

| Bonus (`type`) | Rule | When |
| --- | --- | --- |
| Leadership Bonus (`leadership-bonus`) | 10% of the matching bonus of the members someone sponsored | With each matching closing |
| Repurchase Level Bonus (`repurchase-level`) | 50% of what the buyer paid from the shopping wallet, shared equally by 10 sponsors above (5% each) | Order delivered |
| Repurchase Buyback Bonus (`buyback-bonus`) | 50% of the order's BV to the sponsor, 25% shared by sponsors 2 to 5 | Order delivered |
| Level Bonus (`level-bonus`), **off** | 100, 50, 25, 50, 25, 25, 25, 25 and 50% of the package's PV to sponsors 2 to 10. Level 1 is the direct referral bonus | ID activated |
| Global Activation Bonus (`pool-bonus`), **off** | 150% of the PV of the club's new packages, shared equally by its active members | With each matching closing |
| Leadership Royalty (`royalty-bonus`), **off** | 25% of that PV shared by the Stars (10 active directs with the same package), 50% shared by the Crowns (20 directs) | With each matching closing |

- **Levels follow the sponsor line**, not the tree. An inactive sponsor counts as a level but earns nothing, and nobody takes their place.
- A **repurchase** is an own order by a member whose ID was already active. The order that activates an ID and retail orders are not repurchases.
- A **club** is everyone who joined with the same package. A closing pays the members who were in the club before the period began, so nobody earns from their own package. A Crown is not paid as a Star too.
- Shares are rounded **down** to whole rupees, so they never add up to more than the pool.
- Packages have a PV of 100, 200 and 400; they can also have their own `directBonus` (instead of `direct.percent`) and `weeklyCap` (instead of `matching.weekly_cap`). Zero means the general rule.

**Shopping wallet.** When payouts are released, 10% of the net amount of these six bonuses goes to the shopping wallet and the rest to the income wallet. The incomes of the Ayuvexa PDF are paid to the income wallet in full. The wallet pays up to half of the DP of an own order, with any payment method for the rest. BV is counted in full. A cancelled order puts the amount back.

**Payout limit.** With `payout.limit_pct` at 40, at most ₹40 per ₹100 of sales is paid out:

1. The bonuses on one sale are reduced in proportion if together they exceed 40% of its DP or package price.
2. A matching closing starts with 40% of the period's sales, subtracts everything else paid in the period (rank bonuses and bonanza included, retail profit not), and reduces matching, leadership, pool and royalty in proportion to what is left.
3. If the other bonuses alone were above the limit, the difference (`closing_runs.payout_overrun`) is subtracted from the next closing.

Rank, growth and bonanza amounts themselves are never reduced, so a period can exceed the limit until the next closings have made up for it.

*Why it matters:* an average product order of ₹420 DP has about 200 BV. With half of it redeemed, the default rates pay ₹10 direct, ₹150 buyback and ₹105 repurchase level: **63% of the DP before any matching bonus**.

**Left out until a lawyer has approved them,** because they pay for joining and not for the sale of products: ₹250 per sign-up, the ₹500 Super Fastrack entry and the Circle Guaranteed Cashback. Also not built: the ₹500 joining credit, package upgrades, the LEADER rank with Leader Matching, awards by income level, and the rule that a withdrawal needs active directs.

## 6. API conventions

| Topic | Rule |
| --- | --- |
| Base URL | `/api`. All paths below are relative to it. |
| Format | JSON, camelCase. Uploads use `multipart/form-data`. |
| Auth | `Authorization: Bearer <token>` |
| Dates | UTC ISO-8601 (`2026-12-26T05:00:00.000Z`). Date of birth is `YYYY-MM-DD`. |
| Money and BV | JSON numbers, in rupees |
| Enums | Lower-case in JSON (`active`, `not_uploaded`, `left`) |
| Lists | A **bare array**, newest first. There is no wrapper object, because the frontend expects arrays and filters in the browser. |
| Paging | Optional `page` (from 0) and `size` on any list. The body stays an array; the total is in the `X-Total-Count` header. |
| Date filters | Admin lists accept optional `from` and `to` (`YYYY-MM-DD`). |
| Idempotency | Requests that move money accept an `Idempotency-Key` header. Repeating a key within 24 hours returns the first response. |
| Rate limits | Public endpoints are limited per IP. Exceeding a limit returns `429`. |

**Errors.** The frontend's client reads `message` and shows it to the user, so it must be readable. `errors` is optional detail.

```json
{
  "status": 422,
  "message": "Insufficient wallet balance",
  "errors": { "amount": "Exceeds the available balance" }
}
```

| Status | Used for |
| --- | --- |
| 400 | Malformed request, bad Razorpay signature |
| 401 | No valid session, or wrong login details. **On any 401 the frontend signs the user out**, so never use it for other failures. |
| 403 | Not permitted, or login blocked at sign-in |
| 404 | Not found |
| 409 | Conflicts with current state (already reviewed, already active) |
| 422 | Validation or business rule failure |
| 429 | Too many attempts |
| 502 | Razorpay could not be reached |

**Marks used below:** ★ is an endpoint or field that the first frontend did not have; [section 9](#9-frontend-integration) says which ones it uses now. The "Replaces" column names the frontend service function that calls the endpoint.

### Mock data

With `MOCK_DATA=true` the API answers from sample files instead of the database, for building screens. It is off by default and works only with the `local` profile, which cannot start in production.

- Paths, status codes, fields, permissions, filters and paging are the same as with real data. A test compares every sample with the real reply's fields.
- Replies carry `X-Mock-Data: true`.
- A change is answered with the values that were sent, but nothing is saved, and business rules are not checked.
- Signing in, sessions, passwords, the payment webhook and scheduled jobs are never mocked.

---

## 7. Response models

These shapes are used by several endpoints. Field names and types match what the frontend services return. New optional fields are listed under each model with ★; adding them does not break the UI.

### Session

<!-- shape: login -->
```json
{
  "role": "member",
  "token": "eyJhbGciOi...",
  "user": { "id": "AYU100245", "name": "Arjun Mehta", "email": "arjun.mehta@example.com" },
  "restrictions": { "login": false, "payout": false, "withdrawal": false },
  "mustChangePassword": false
}
```

An admin session has no `restrictions` or `mustChangePassword`:

<!-- shape: adminLogin -->
```json
{
  "role": "admin",
  "token": "eyJhbGciOi...",
  "user": { "id": "ADMIN", "name": "Administrator", "email": "admin@ayuvexa.com" }
}
```

### Member

<!-- shape: member.getProfile -->
```json
{
  "id": "AYU100245",
  "name": "Arjun Mehta",
  "email": "arjun.mehta@example.com",
  "mobile": "9876500245",
  "dob": "1992-08-17",
  "gender": "Male",
  "address": "24, Civil Lines",
  "city": "Lucknow",
  "state": "Uttar Pradesh",
  "pincode": "226001",
  "pan": "ABCPM1234K",
  "sponsorId": "AYU100001",
  "sponsorName": "Ayuvexa Lifecare",
  "position": "left",
  "parentId": "AYU100001",
  "leftId": "AYU100246",
  "rightId": "AYU100273",
  "leftCount": 27,
  "rightCount": 20,
  "leftBv": 12800,
  "rightBv": 7700,
  "selfBv": 2650,
  "selfDp": 4100,
  "level": 0,
  "rankLevel": 1,
  "status": "active",
  "joinedAt": "2026-03-18T05:00:00.000Z",
  "activatedAt": "2026-03-21T05:00:00.000Z",
  "nominee": { "name": "Sneha Mehta", "relation": "Spouse" },
  "bank": {
    "accountName": "Arjun Mehta",
    "accountNumber": "50100234567812",
    "ifsc": "HDFC0001234",
    "bankName": "HDFC Bank",
    "branch": "Hazratganj, Lucknow"
  },
  "kyc": {
    "aadhaar": { "status": "approved", "fileName": "aadhaar-front.jpg", "updatedAt": "2026-03-31T05:00:00.000Z" },
    "pan": { "status": "pending", "fileName": "pan-card.pdf", "updatedAt": "2026-12-23T05:00:00.000Z" },
    "bank": { "status": "not_uploaded", "fileName": null, "updatedAt": null }
  },
  "kycStatus": "pending",
  "restrictions": { "login": false, "payout": false, "withdrawal": false }
}
```

- `parentId` is null, or the company ID, for a member at the top of a tree. The UI treats both the same way.
- Unset text fields are `""` or null. `bank`, `nominee` and `kyc` are always objects, never null.
- ★ `carryForwardLeftBv`, `carryForwardRightBv`
- ★ `fatherName`, `altPhone`, `country`, `bank.accountType`, `kyc.<doc>.remark`, and `photoUrl` (null without a photo; send the token when loading it)

### AdminMember

Everything in **Member**, plus the login state. Returned by all `/admin/members` endpoints.

<!-- extends: member.getProfile / admin.getMembers -->
```json
{
  "hasLogin": true,
  "mustChangePassword": false,
  "loginIssuedAt": "2026-03-18T05:00:00.000Z"
}
```

### MemberSummary

<!-- shape: team.direct[0] -->
```json
{
  "id": "AYU100246",
  "name": "Jyoti Maurya",
  "mobile": "9637395761",
  "city": "Jaipur",
  "state": "Rajasthan",
  "position": "left",
  "sponsorId": "AYU100245",
  "sponsorName": "Arjun Mehta",
  "joinedAt": "2026-04-29T05:00:00.000Z",
  "activatedAt": null,
  "status": "inactive",
  "rankLevel": 0,
  "selfBv": 0,
  "leftBv": 6800,
  "rightBv": 6000,
  "leftCount": 14,
  "rightCount": 13
}
```

★ `parentId`, `carryForwardLeftBv`, `carryForwardRightBv`, and `packageAmount`, shown in the demo's level report

### DownlineMember

A **MemberSummary** plus two fields. `level` is relative to the member being viewed.

<!-- extends: team.direct[0] / team.downline[0] -->
```json
{ "level": 1, "leg": "left" }
```

### TreeNode

A **MemberSummary** plus child nodes. At the deepest level returned, `left` and `right` are null and `hasMoreLeft` / `hasMoreRight` say whether children exist. Shown here with the shared fields removed:

<!-- extends: team.direct[0] / team.tree -->
```json
{
  "left": null,
  "right": null,
  "hasMoreLeft": true,
  "hasMoreRight": true
}
```

### Product

<!-- shape: admin.getProducts[0] -->
```json
{
  "id": "p101",
  "name": "Tulsi Immunity Syrup",
  "category": "health-care",
  "mrp": 450,
  "dp": 300,
  "bv": 150,
  "size": "200 ml",
  "description": "Ayurvedic blend of five tulsi varieties with mulethi and giloy.",
  "rating": 4.7,
  "stock": 120,
  "bestSeller": true,
  "isActive": true
}
```

- ★ `sku`, `pv`, `imageUrl`, `ingredients`, `usage`, `ayushLicenceNo`
- ★ Admin only: `hsnCode`, `gstRate`, `reorderLevel`, `nextExpiry`, `version`

### Order

<!-- shape: shop.orders[0] -->
```json
{
  "id": "ORD7102",
  "memberId": "AYU100245",
  "memberName": "Arjun Mehta",
  "date": "2026-12-17T05:00:00.000Z",
  "items": [
    { "productId": "p102", "name": "Liver Care Enzyme Tonic", "qty": 1, "dp": 420, "mrp": 650, "bv": 220 }
  ],
  "totalDp": 420,
  "totalBv": 220,
  "paymentMode": "UPI",
  "status": "delivered",
  "address": "24, Civil Lines, Lucknow, Uttar Pradesh - 226001"
}
```

★ `totalPv`, `payable` (the MRP total for retail orders, otherwise the DP total), `walletAmount`, `shoppingAmount`, `gatewayAmount`, `type` (`repurchase` or `retail`), `invoiceNo`, `courier`, `trackingNo`, `cancelReason`, `paymentMethod`, `orderStatus` (the database status, for example `CONFIRMED`)

### RankProgress

`current` is null for an unranked member; `next` is null at the top rank. All volumes leave out orders that are not delivered yet, so they can be lower than the BV on the [Member](#member).

<!-- shape: member.getRankProgress -->
```json
{
  "current": {
    "level": 1, "name": "AYU-Spark", "qualifyDp": 2500, "selfBv": 500, "promoBv": 7000,
    "growthBonus": 1000, "maintBv": 1500, "maintBonus": 1000, "gift": "Coffee Mug", "giftIcon": "Coffee"
  },
  "next": {
    "level": 2, "name": "AYU-Crystel", "qualifyDp": 5000, "selfBv": 1000, "promoBv": 15000,
    "growthBonus": 2500, "maintBv": 4500, "maintBonus": 2500, "gift": "T-Shirt", "giftIcon": "Shirt"
  },
  "selfBv": 2650,
  "selfDp": 4100,
  "leftBv": 12800,
  "rightBv": 7700,
  "monthLeftBv": 900,
  "monthRightBv": 1050,
  "maintained": false
}
```

### Income

<!-- shape: income.list[0] -->
```json
{
  "id": "INC5026",
  "type": "matching-bonus",
  "description": "Week 26 matching (100 BV matched)",
  "date": "2026-12-20T05:00:00.000Z",
  "gross": 100,
  "tds": 2,
  "adminCharge": 5,
  "net": 93,
  "memberId": "AYU100245",
  "status": "unpaid",
  "matchedBv": 100
}
```

`matchedBv` appears only on matching bonuses. Rank awards carry `gift`, and direct referral bonuses carry ★ `fromMemberId` and `baseBv`. Admin endpoints add `memberName`.

### WalletEntry

<!-- shape: wallet.getLedger[0] -->
```json
{
  "id": "TXN44",
  "date": "2026-12-24T05:00:00.000Z",
  "description": "Withdrawal to bank account",
  "type": "debit",
  "amount": 2000,
  "ref": "WDR3306",
  "source": "withdrawal",
  "balance": 5845
}
```

### Withdrawal

<!-- shape: wallet.getWithdrawals[0] -->
```json
{
  "id": "WDR3306",
  "memberId": "AYU100245",
  "memberName": "Arjun Mehta",
  "amount": 2000,
  "charges": 100,
  "net": 1900,
  "requestedAt": "2026-12-24T05:00:00.000Z",
  "processedAt": null,
  "status": "pending",
  "utr": null,
  "remark": null
}
```

★ `bank` (`accountName`, `accountNumber`, `ifsc`, `bankName`, `branch`): the account as it was when the member asked. The lists and the review reply carry it; the reply to a new request does not.

### FundRequest

<!-- shape: wallet.getFundRequests[0] -->
```json
{
  "id": "FR2204",
  "memberId": "AYU100245",
  "memberName": "Arjun Mehta",
  "amount": 2500,
  "mode": "UPI",
  "utr": "UPI858795350",
  "requestedAt": "2026-12-25T05:00:00.000Z",
  "status": "pending",
  "remark": null
}
```

★ `receiptUrl` (null without a receipt; send the token when loading it)

### Activation

<!-- shape: myActivations[0] -->
```json
{
  "id": "ACT9056",
  "memberId": "AYU100258",
  "memberName": "Pooja Agarwal",
  "packageId": "starter",
  "packageName": "Starter Wellness Kit",
  "amount": 2500,
  "bv": 500,
  "mode": "Top-up wallet",
  "paidBy": "AYU100245",
  "activatedAt": "2026-11-23T05:00:00.000Z",
  "deliveryStatus": "delivered",
  "deliveredAt": "2026-11-28T05:00:00.000Z"
}
```

`paidBy` is null for admin activations. ★ `sponsorId`, `city`, `mobile` and `joinedAt` of the activated member, for the delivery report, and `items` (`[{ "name", "qty" }]`), the contents of the kit.

### JoinRequest

<!-- shape: admin.getJoinRequests[0] -->
```json
{
  "id": "JR5001",
  "name": "Rakesh Chauhan",
  "email": "rakesh.chauhan31@example.com",
  "mobile": "9816651350",
  "city": "Ranchi",
  "state": "Jharkhand",
  "dob": "1990-03-10",
  "gender": "Male",
  "pincode": "226001",
  "sponsorId": "AYU100245",
  "sponsorName": "Arjun Mehta",
  "position": "right",
  "requestedAt": "2026-12-26T05:00:00.000Z",
  "status": "pending",
  "memberId": null,
  "remark": null
}
```

A reviewed request also has `reviewedAt`.

### Ticket

<!-- shape: tickets[0] -->
```json
{
  "id": "TKT1077",
  "memberId": "AYU100245",
  "memberName": "Arjun Mehta",
  "kind": "complaint",
  "subject": "PAN KYC still pending",
  "message": "I uploaded my PAN card three days ago, status still shows pending.",
  "createdAt": "2026-12-24T05:00:00.000Z",
  "status": "open",
  "reply": null
}
```

For administrators, ★ `mobile` and `email` of the member are added.

### Enquiry

<!-- shape: admin.getEnquiries[0] -->
```json
{
  "id": "ENQ3001",
  "name": "Divya Jaiswal",
  "email": "divya.jaiswal22@example.com",
  "mobile": "9827392949",
  "subject": "Distributorship in Patna",
  "message": "I want to start the business in Patna. Please share joining details.",
  "createdAt": "2026-12-25T05:00:00.000Z",
  "status": "open",
  "reply": null
}
```

### CompanyBank

<!-- shape: banks[0] -->
```json
{
  "id": "BNK1",
  "bankName": "State Bank of India",
  "accountName": "Ayuvexa Lifecare Pvt. Ltd.",
  "accountNumber": "39876543210",
  "ifsc": "SBIN0001234",
  "branch": "Hazratganj, Lucknow",
  "upi": "ayuvexa@sbi",
  "active": true
}
```

---

## 8. REST API

**Role column:** `Public`, `USER` (`ROLE_USER`, own account only), `ADMIN` (`ROLE_ADMIN`), or `Any` (either role, signed in). Success is `200` unless stated; creations return `201`.

### 8.1 Auth and public

| Method | Path | Role | Replaces |
| --- | --- | --- | --- |
| POST | `/auth/login` | Public | `authService.login` |
| POST | `/auth/admin/login` | Public | `authService.adminLogin` |
| GET | `/auth/session` | Any | `authService.getSession` |
| POST | `/auth/logout` ★ | Any | – |
| POST | `/auth/change-password` | Any | `authService.changePassword` |
| POST | `/auth/forgot-password` | Public | `authService.forgotPassword` |
| POST | `/join-requests` | Public | `authService.submitJoinRequest` |
| GET | `/members/{memberId}/lookup` | Public | `teamService.lookupMember` |
| POST | `/enquiries` | Public | `supportService.sendEnquiry` |
| GET | `/company-banks` | Any | `supportService.getCompanyBanks` |
| GET | `/config` ★ | Public | `shopService.getConfig` |
| GET | `/masters/locations` ★ | Public | `INDIAN_STATES` |
| GET | `/health` | Public | `healthService.check` |

**POST `/auth/login`**: `userId` is a member ID or email, case-insensitive.

```json
{ "userId": "AYU100245", "password": "demo@123" }
```

Returns a [Session](#session). Errors: `401` "Invalid Member ID or password"; `403` "Your login has been blocked by the administrator. Please contact support."; `429` after repeated failures.

**POST `/auth/admin/login`**

```json
{ "username": "ADMIN", "password": "********" }
```

Returns an admin [Session](#session). Error: `401` "Invalid admin credentials".

**GET `/auth/session`** returns the current [Session](#session) with a fresh token.

**POST `/auth/logout`** revokes the session. Returns `204`.

**POST `/auth/change-password`**: a member may also send `memberId`, as the frontend does today; it must match the token.

```json
{ "memberId": "AYU100245", "currentPassword": "old-password", "newPassword": "new-password" }
```

```json
{ "message": "Password updated successfully" }
```

Ends the user's other sessions. Errors: `422` "Current password is incorrect" (not `401`, which would sign the user out) or "Use at least 8 characters".

**POST `/auth/forgot-password`**: opens a support ticket for the admin. The reply is the same whether or not the account exists.

```json
{ "userId": "AYU100245" }
```

```json
{ "message": "If the account exists, your request has been sent to the administrator, who will share a new password on your registered mobile or email." }
```

**POST `/join-requests`**: an empty `sponsorId` means joining directly under the company. The extra form fields `joinBy` and `agree` may be sent and are ignored.

```json
{
  "name": "Rakesh Chauhan", "email": "rakesh@example.com", "mobile": "9816651350",
  "dob": "1990-03-10", "gender": "Male", "city": "Ranchi", "state": "Jharkhand",
  "pincode": "226001", "sponsorId": "AYU100245", "position": "right"
}
```

Returns `201` and a [JoinRequest](#joinrequest). Errors (`422`): unknown sponsor; under 18; email or mobile already registered or awaiting approval.

**GET `/members/{memberId}/lookup`**: confirms a sponsor or transfer receiver. IDs are sequential, so limit this strictly per IP to prevent harvesting of names.

```json
{ "id": "AYU100245", "name": "Arjun Mehta" }
```

**POST `/enquiries`**

```json
{ "name": "Divya Jaiswal", "email": "divya@example.com", "mobile": "9827392949", "subject": "Distributorship in Patna", "message": "Please share joining details." }
```

```json
{ "message": "Thank you! Our team will get back to you shortly." }
```

**GET `/company-banks`** returns active accounts only, as `[`[CompanyBank](#companybank)`]`.

**GET `/config`** ★ supplies the plan values that are hard-coded in the frontend, so that admin changes reach the UI. `ranks` lists all 15. `incentiveTypes` leaves out the bonuses that are switched off. Each package also has `pv`, its `weeklyCap` and `contents` (`["2 × Liver Care Enzyme Tonic"]`), and there are `shoppingMaxOrderPercent` and `shoppingIncomeSharePercent`.

```json
{
  "categories": [ { "id": "health-care", "name": "Health Care", "icon": "HeartPulse", "tone": "#e7a93b" } ],
  "incentiveTypes": [ { "id": "matching-bonus", "name": "Weekly Matching Bonus", "short": "Paid weekly on matched BV", "icon": "Scale" } ],
  "ranks": [ { "level": 1, "name": "AYU-Spark", "qualifyDp": 2500, "selfBv": 500, "promoBv": 7000, "growthBonus": 1000, "maintBv": 1500, "maintBonus": 1000, "gift": "Coffee Mug", "giftIcon": "Coffee" } ],
  "activationPackages": [ { "id": "starter", "name": "Starter Wellness Kit", "amount": 2500, "bv": 500 } ],
  "kycDocuments": [ { "id": "aadhaar", "name": "Aadhaar Card", "purpose": "Address proof" } ],
  "matchingIncomePerBv": 1,
  "matchingFrequency": "weekly",
  "matchingWeeklyCap": 5000,
  "directReferralPercent": 5,
  "minWithdrawal": 100,
  "adminChargeRate": 0.05,
  "tdsRate": 0.02
}
```

`matchingIncomePerBv` is `matching.percent / 100`, the form the UI already displays. `incentiveTypes` includes `{ "id": "direct-referral", "name": "Direct Referral Bonus", "short": "On purchases by members you sponsor", "icon": "UserPlus" }`.

**GET `/masters/locations`** ★ returns active countries, states and cities in the shape used by [`/admin/masters`](#8147-masters-and-settings), without `banks`.

**GET `/health`** returns `{ "status": "UP" }`.

### 8.2 User dashboard, profile and support

| Method | Path | Role | Permission | Replaces |
| --- | --- | --- | --- | --- |
| GET | `/members/{memberId}/dashboard` | USER | `profile:view` | `memberService.getDashboard` |
| GET | `/members/{memberId}` | USER | `profile:view` | `memberService.getProfile` |
| PATCH | `/members/{memberId}` | USER | `profile:edit` | `memberService.updateProfile` |
| POST | `/members/{memberId}/photo` ★ | USER | `profile:edit` | – |
| GET | `/members/{memberId}/photo` ★ | USER, ADMIN | `profile:view` / `members:view` | – |
| POST | `/members/{memberId}/kyc/{documentId}` | USER | `kyc:upload` | `memberService.uploadKyc` |
| GET | `/members/{memberId}/kyc/{documentId}/file` ★ | USER, ADMIN | `kyc:upload` / `kyc:review` | – |
| GET | `/members/{memberId}/rank-progress` | USER | `ranks:view` | `memberService.getRankProgress` |
| GET | `/members/{memberId}/rewards` ★ | USER | `ranks:view` | – |
| GET | `/members/{memberId}/incomes` | USER | `income:view` | `incomeService.list` |
| GET | `/members/{memberId}/matching` | USER | `income:view` | `incomeService.matching` |
| GET | `/members/{memberId}/tickets` | USER | `support:use` | `supportService.getTickets` |
| POST | `/members/{memberId}/tickets` | USER | `support:use` | `supportService.createTicket` |

**GET `/members/{memberId}/dashboard`**

`member` is a [Member](#member), `rank` a [RankProgress](#rankprogress), `recentIncomes` up to five [Income](#income) rows and `recentJoinees` up to five [Member](#member) rows. They are shortened here.

<!-- top: member.getDashboard -->
```json
{
  "member": { "id": "AYU100245" },
  "canViewIncome": true,
  "totalEarnings": 16713,
  "unpaidEarnings": 93,
  "walletBalance": 5845,
  "topupBalance": 5000,
  "package": { "name": "Family Care Kit", "amount": 5000, "bv": 1000 },
  "team": { "total": 47, "active": 38, "inactive": 9, "left": 27, "right": 20, "direct": 18, "directActive": 16 },
  "bv": { "self": 2650, "left": 12800, "right": 7700, "carryLeft": 0, "carryRight": 600, "matched": 8950 },
  "rank": { "maintained": false },
  "incomeSeries": [ { "label": "Jul", "value": 1691 } ],
  "incomeByType": [
    { "id": "retail-profit", "name": "Retail Profit", "short": "Up to 40% margin on MRP", "icon": "Tag", "total": 3281, "unpaid": 0 }
  ],
  "recentIncomes": [],
  "recentJoinees": []
}
```

- `incomeSeries` has six months, oldest first. `incomeByType` has every bonus type that is switched on.
- `bv.carryLeft` and `bv.carryRight` are `carryForwardLeftBv` and `carryForwardRightBv` under the names the dashboard already uses.
- `package` is null if the ID has no activation.
- With the `payout` restriction, `canViewIncome` is false, totals are 0 and `recentIncomes` is empty.
- **Privacy:** the mock sends complete member records in `recentJoinees`. The backend must blank `bank`, `pan`, `kyc`, `nominee`, `dob` and `address` for other members.

**PATCH `/members/{memberId}`**: any subset of these fields. Sending `bank` returns `403` "Bank details can only be changed by the administrator".

```json
{
  "name": "Arjun Mehta", "email": "arjun@example.com", "mobile": "9876500245", "dob": "1992-08-17",
  "gender": "Male", "address": "24, Civil Lines", "city": "Lucknow", "state": "Uttar Pradesh",
  "pincode": "226001", "nominee": { "name": "Sneha Mehta", "relation": "Spouse" }
}
```

Returns the updated [Member](#member). Error: `422` if the email or mobile is in use.

**POST `/members/{memberId}/kyc/{documentId}`**: `documentId` is `aadhaar`, `pan` or `bank`. Send `multipart/form-data` with a `file` part. Returns the member's `kyc` object:

<!-- shape: member.getProfile.kyc -->
```json
{
  "aadhaar": { "status": "approved", "fileName": "aadhaar-front.jpg", "updatedAt": "2026-03-31T05:00:00.000Z" },
  "pan": { "status": "pending", "fileName": "pan-card.pdf", "updatedAt": "2026-12-23T05:00:00.000Z" },
  "bank": { "status": "pending", "fileName": "passbook.jpg", "updatedAt": "2026-12-26T05:00:00.000Z" }
}
```

Errors: `409` if already approved; `422` for a wrong type or a file over 2 MB.

**POST `/members/{memberId}/photo`** ★ takes `multipart/form-data` (`file`, JPG or PNG) for the ID card and returns `{ "photoUrl": "/api/members/AYU100245/photo?v=12" }`. **GET** the same path for the picture: the member's own, or any for an administrator. The frontend has no upload button yet.

**GET `/members/{memberId}/rank-progress`** returns a [RankProgress](#rankprogress).

**GET `/members/{memberId}/rewards`** ★ fills the demo's Reward Status screen. `status` is `pending` (not achieved), `achieved` or `delivered`.

```json
[
  { "rankLevel": 1, "rankName": "AYU-Spark", "gift": "Coffee Mug", "requiredBv": 7000, "leftBv": 12800, "rightBv": 7700, "status": "delivered", "achievedAt": "2026-06-04T05:00:00.000Z", "deliveredAt": "2026-06-11T05:00:00.000Z" }
]
```

**GET `/members/{memberId}/incomes`**: optional `type` (an incentive ID) and `status` (`paid` or `unpaid`). Returns `[`[Income](#income)`]`. The demo's "Current Income" screen is `?status=unpaid`.

**GET `/members/{memberId}/matching`**: closings, newest first. `week` is the calendar week; in daily mode it holds the day (`14 Dec`). Periods in which nothing changed for the member are left out. ★ `percent`, `cappedAmount`, and `net` (after TDS and admin charge).

<!-- shape: income.matching -->
```json
[
  {
    "id": "WK1", "week": "Week 26", "from": "2026-12-13T05:00:00.000Z", "to": "2026-12-19T05:00:00.000Z",
    "newLeft": 100, "newRight": 350, "leftBv": 100, "rightBv": 700, "matchedBv": 100,
    "carryLeft": 0, "carryRight": 600, "amount": 100
  }
]
```

**POST `/members/{memberId}/tickets`**: `kind` is `complaint` or `suggestion`. Returns `201` and a [Ticket](#ticket). The GET returns `[`[Ticket](#ticket)`]`.

```json
{ "kind": "complaint", "subject": "PAN KYC still pending", "message": "Uploaded three days ago." }
```

### 8.3 Genealogy and team

| Method | Path | Role | Query | Replaces |
| --- | --- | --- | --- | --- |
| GET | `/team/tree/{rootId}` | USER | `depth` (default 3, max 5) | `teamService.getTree` |
| GET | `/members/{memberId}/downline` | USER | `side` = `all`, `left`, `right` | `teamService.getDownline` |
| GET | `/members/{memberId}/direct` | USER | ★ `status`, `from`, `to` | `teamService.getDirect` |
| GET | `/members/{memberId}/levels` | USER | ★ `from`, `to` | `teamService.getLevelWise` |
| GET | `/members/{memberId}/bv-summary` ★ | USER | – | – |

Permission: `team:view`. `from` and `to` are joining dates.

- **Tree** returns a [TreeNode](#treenode), nested to `depth` levels. Error: `403` "This member is not in your downline". To go deeper, request the tree again with a lower member as `rootId`.
- **Downline** returns `[`[DownlineMember](#downlinemember)`]`: everyone placed below the member.
- **Direct** returns `[`[MemberSummary](#membersummary)`]`: everyone the member **sponsored**, wherever they are placed.
- **Levels** groups the downline by placement level. `members` holds [DownlineMember](#downlinemember) rows.

<!-- top: admin.getLevelWise.levels[0] -->
```json
[
  { "level": 1, "total": 2, "active": 1, "inactive": 1, "members": [] }
]
```

**Binary tree example** (`GET /team/tree/AYU100245?depth=1`). Each node has all TreeNode fields; only the main ones are shown.

```json
{
  "id": "AYU100245", "name": "Arjun Mehta", "position": "left", "sponsorId": "AYU100001", "status": "active",
  "leftBv": 12800, "rightBv": 7700, "leftCount": 27, "rightCount": 20,
  "carryForwardLeftBv": 0, "carryForwardRightBv": 600,
  "left": {
    "id": "AYU100246", "name": "Jyoti Maurya", "position": "left", "sponsorId": "AYU100245", "parentId": "AYU100245", "status": "inactive",
    "leftBv": 6800, "rightBv": 6000, "left": null, "right": null, "hasMoreLeft": true, "hasMoreRight": true
  },
  "right": {
    "id": "AYU100273", "name": "Swati Maurya", "position": "right", "sponsorId": "AYU100245", "parentId": "AYU100245", "status": "active",
    "leftBv": 1600, "rightBv": 5500, "left": null, "right": null, "hasMoreLeft": true, "hasMoreRight": true
  },
  "hasMoreLeft": false,
  "hasMoreRight": false
}
```

**GET `/members/{memberId}/bv-summary`** ★: both legs, and an estimate for the period still open.

```json
{
  "memberId": "AYU100245",
  "leftBv": 12800,
  "rightBv": 7700,
  "leftCount": 27,
  "rightCount": 20,
  "carryForwardLeftBv": 0,
  "carryForwardRightBv": 600,
  "currentPeriod": {
    "frequency": "weekly",
    "from": "2026-12-21",
    "to": "2026-12-27",
    "newLeftBv": 250,
    "newRightBv": 100,
    "matchableBv": 250,
    "matchingPercent": 100,
    "estimatedBonus": 250,
    "cap": 5000
  }
}
```

Here the left leg has 0 + 250 and the right leg 600 + 100, so 250 BV can match. `estimatedBonus` is before deductions, and is null if the member has the `payout` restriction.

> The demo's level report groups by *sponsor* level, which is why its level 1 has 64 members. The frontend groups by *placement* level, where level 1 has at most two. This specification follows the frontend.

### 8.4 Products

| Method | Path | Role | Query | Replaces |
| --- | --- | --- | --- | --- |
| GET | `/products` | Public | `category`, `q`, `bestSeller` | `shopService.getProducts` |
| GET | `/products/{productId}` | Public | – | `shopService.getProduct` |
| GET | `/products/{productId}/image` ★ | Public | – | – (the address in `imageUrl`) |
| GET | `/categories` ★ | Public | – | `CATEGORIES` |

Products return `[`[Product](#product)`]` or one [Product](#product). Hidden products are left out of the list and return `404` "Product not found". Categories return the `categories` array from `/config`.

### 8.5 Cart ★

The frontend keeps its cart in `localStorage`. These endpoints make it follow the member across devices. Responses use the frontend's own line shape, `{ product, qty }`. Role USER, permission `shop:order`.

| Method | Path | Body | Purpose |
| --- | --- | --- | --- |
| GET | `/members/{memberId}/cart` | – | Read |
| POST | `/members/{memberId}/cart/items` | `{ "productId": "p101", "qty": 1 }` | Add; increases an existing line |
| PATCH | `/members/{memberId}/cart/items/{productId}` | `{ "qty": 3 }` | Set quantity; 0 removes |
| DELETE | `/members/{memberId}/cart/items/{productId}` | – | Remove a line |
| POST | `/members/{memberId}/cart/merge` | `{ "items": [ { "productId": "p101", "qty": 2 } ] }` | Merge the browser cart after sign-in, keeping the larger quantity |
| DELETE | `/members/{memberId}/cart` | – | Empty |

Every call returns the whole cart. `product` is a full [Product](#product), shortened here. Prices are always current.

```json
{
  "lines": [ { "product": { "id": "p101", "name": "Tulsi Immunity Syrup", "mrp": 450, "dp": 300, "bv": 150, "stock": 120 }, "qty": 2 } ],
  "count": 2,
  "totals": { "mrp": 900, "dp": 600, "bv": 300 },
  "warnings": []
}
```

`warnings` lists lines that are hidden or short of stock, for example `{ "productId": "p603", "message": "Out of stock" }`.

### 8.6 Orders

| Method | Path | Role | Replaces |
| --- | --- | --- | --- |
| GET | `/members/{memberId}/orders` | USER | `shopService.getOrders` |
| GET | `/members/{memberId}/orders/{orderId}` ★ | USER | – |
| POST | `/members/{memberId}/orders/{orderId}/cancel` ★ | USER | – |
| GET | `/members/{memberId}/orders/{orderId}/invoice` ★ | USER | – |

Permission: `shop:order`. Orders are **created** through [`POST /payments/create-order`](#87-payments), whichever way they are paid.

**GET orders**: optional `status` and `includePending=true`. Returns `[`[Order](#order)`]`.

**POST cancel**: body `{ "reason": "Ordered by mistake" }`. Returns the [Order](#order). Error: `409` once shipped.

**GET invoice**: returns JSON. A PDF version is not built yet. Numbers run without gaps within a financial year. Error: `409` before payment. The GST rate and HSN code below are only examples.

```json
{
  "invoiceNo": "AYU/26-27/000123",
  "issuedAt": "2026-12-17T05:00:00.000Z",
  "orderId": "ORD7102",
  "seller": { "name": "Ayuvexa Lifecare Pvt. Ltd.", "gstin": "09XXXXXXXXXXXXX", "address": "Registered Office, India", "state": "Uttar Pradesh" },
  "buyer": { "id": "AYU100245", "name": "Arjun Mehta", "address": "24, Civil Lines, Lucknow, Uttar Pradesh - 226001", "state": "Uttar Pradesh" },
  "lines": [
    { "productId": "p102", "name": "Liver Care Enzyme Tonic", "hsnCode": "3004", "batchNo": "LCT-2611", "expiryDate": "2028-10-31", "qty": 1, "rate": 420, "gstRate": 5, "taxable": 400, "cgst": 10, "sgst": 10, "igst": 0, "total": 420 }
  ],
  "taxable": 400, "cgst": 10, "sgst": 10, "igst": 0, "total": 420,
  "payment": { "mode": "UPI", "wallet": 0, "razorpay": 420 }
}
```

Prices include GST, so `taxable = total / (1 + rate)`. Delivery in the seller's state splits tax into CGST and SGST; elsewhere it is IGST.

### 8.7 Payments

| Method | Path | Role | Replaces |
| --- | --- | --- | --- |
| POST | `/payments/create-order` | USER | `shopService.placeOrder` |
| POST | `/payments/verify` ★ | USER | – |
| POST | `/payments/webhook` ★ | Public, signed | – |
| GET | `/payments/orders/{orderId}` ★ | USER | – |

Permission for the USER endpoints: `shop:order`. With the `/api` base these are `POST /api/payments/create-order`, `/api/payments/verify` and `/api/payments/webhook`. The member is taken from the token.

#### Step 1: POST `/payments/create-order`

```json
{
  "items": [ { "productId": "p102", "qty": 1 } ],
  "paymentMethod": "WALLET_PLUS_RAZORPAY",
  "walletAmount": 120,
  "address": "24, Civil Lines, Lucknow, Uttar Pradesh - 226001"
}
```

| Field | Required | Notes |
| --- | --- | --- |
| `items` | No | Omit to order the saved cart |
| `paymentMethod` | Yes | `RAZORPAY`, `WALLET` or `WALLET_PLUS_RAZORPAY` |
| `walletAmount` | No | Split payments only |
| `shoppingAmount` | No | Paid from the shopping wallet, with any payment method for the rest. At most `shopping.max_order_pct` of the DP; not for `RETAIL` |
| `address` | Yes | |
| `shipping` | No | `{ name, mobile, line1, city, state, pincode }`. Without it, the member's own state is used to calculate GST. |
| `orderType` | No | `REPURCHASE` (default, priced at DP) or `RETAIL` (sold to a customer at MRP) |
| `customerName`, `customerMobile` | For `RETAIL` | |

Send an `Idempotency-Key` header so that a double click does not create two orders. A repeat returns the same order, or `409` for the moment in which the first request is still waiting for Razorpay.

With `shipping`, the address is built from its fields and `address` can be left out.

A `RETAIL` order earns the member retail profit when it is delivered. It is the only source of `retail-profit` income (decision 9), and can only be paid by `RAZORPAY`, since the customer's money must reach the company.

Returns `201`: every [Order](#order) field, plus the payment fields. Shortened here:

```json
{
  "id": "ORD7530",
  "status": "pending",
  "orderStatus": "PENDING",
  "totalDp": 420,
  "paymentMethod": "WALLET_PLUS_RAZORPAY",
  "paymentMode": "Wallet + Razorpay",
  "walletAmount": 120,
  "gatewayAmount": 300,
  "razorpayOrderId": "order_ABC123",
  "amount": 30000,
  "currency": "INR",
  "keyId": "rzp_test_xxx",
  "expiresAt": "2026-12-26T05:15:00.000Z",
  "mock": false,
  "mockPayment": null
}
```

- **`amount` is in paise** and covers only the Razorpay part. All other money fields are in rupees.
- For `WALLET`, `status` is already `processing`, `razorpayOrderId` and `keyId` are null, and `amount` is 0.
- In mock mode, `mockPayment` holds the exact body to send to `verify`.

Errors: `422` "Your cart is empty", "Tulsi Immunity Syrup is out of stock", "Insufficient wallet balance. Add funds or choose another payment mode.", or a wallet amount that leaves less than ₹1 for Razorpay; `502` "Payment service is unavailable. Please try again."

#### Step 2: POST `/payments/verify`

The body is what Razorpay's checkout passes to its success handler, unchanged.

```json
{
  "razorpay_order_id": "order_ABC123",
  "razorpay_payment_id": "pay_XYZ789",
  "razorpay_signature": "9ef4dffbfd84f1318f6739a3ce19f9d85851857ae648f114332d8401e0949a3d"
}
```

Returns the [Order](#order). The database status is now `CONFIRMED`:

```json
{ "id": "ORD7530", "status": "processing", "orderStatus": "CONFIRMED", "paymentMethod": "WALLET_PLUS_RAZORPAY", "paymentMode": "Wallet + UPI" }
```

| Status | Meaning |
| --- | --- |
| `200` | Confirmed, or already confirmed earlier |
| `202` | Signature is valid but Razorpay has not captured the money yet. The webhook will finish it. |
| `400` | "Payment could not be verified" |
| `404` | No such payment for this member |
| `409` | The order had expired; a refund has been started |

#### Step 3: POST `/payments/webhook`

Called by Razorpay, not the browser. No JWT is needed; the signature is the authentication.

```http
X-Razorpay-Signature: <HMAC-SHA256 of the raw body, hex>
X-Razorpay-Event-Id: <unique event ID>
```

```json
{
  "event": "payment.captured",
  "payload": {
    "payment": {
      "entity": { "id": "pay_XYZ789", "order_id": "order_ABC123", "amount": 30000, "currency": "INR", "status": "captured", "method": "upi" }
    }
  }
}
```

(Razorpay sends more fields.) Returns `200` once processed, for duplicates, and for events that are ignored. Returns `400` for a bad signature, and `500` if processing fails so that Razorpay sends it again.

In the Razorpay dashboard, register `https://<domain>/api/payments/webhook` for `payment.captured`, `payment.failed`, `order.paid` and `refund.processed`.

#### GET `/payments/orders/{orderId}`

Returns the same fields as `create-order`. Use it to check a payment after a `202`, or to reopen checkout for an unpaid order with the same `razorpayOrderId`.

### 8.8 Wallet and payouts

| Method | Path | Permission | Replaces |
| --- | --- | --- | --- |
| GET | `/members/{memberId}/wallet` | `wallet:view` | `walletService.getSummary` |
| GET | `/members/{memberId}/wallet/ledger` | `wallet:view` | `walletService.getLedger` |
| GET | `/members/{memberId}/topup-wallet` | `wallet:view` | `walletService.getTopupSummary` |
| GET | `/members/{memberId}/topup-wallet/ledger` | `wallet:view` | `walletService.getTopupLedger` |
| GET | `/members/{memberId}/shopping-wallet` | `wallet:view` | `walletService.getShoppingSummary` |
| GET | `/members/{memberId}/shopping-wallet/ledger` | `wallet:view` | `walletService.getShoppingLedger` |
| GET | `/members/{memberId}/conversions` | `wallet:view` | `walletService.getConversions` |
| POST | `/members/{memberId}/conversions` | `wallet:transfer` | `walletService.convertToTopup` |
| GET | `/members/{memberId}/fund-requests` | `wallet:view` | `walletService.getFundRequests` |
| POST | `/members/{memberId}/fund-requests` | `wallet:fund-request` | `walletService.requestFund` |
| POST | `/members/{memberId}/fund-requests/{requestId}/receipt` ★ | `wallet:fund-request` | – |
| GET | `/members/{memberId}/fund-requests/{requestId}/receipt` ★ | `wallet:view` / `fund-requests:review` | – |
| GET | `/members/{memberId}/transfers` | `wallet:view` | `walletService.getTransfers` |
| POST | `/members/{memberId}/transfers` | `wallet:transfer` | `walletService.transfer` |
| GET | `/members/{memberId}/withdrawals` | `wallet:view` | `walletService.getWithdrawals` |
| POST | `/members/{memberId}/withdrawals` | `wallet:withdraw` | `walletService.withdraw` |

All are role USER. An administrator may also open receipts.

**GET wallet**

<!-- shape: wallet.getSummary -->
```json
{ "balance": 5845, "credited": 31620, "debited": 25775, "pendingWithdrawal": 2000 }
```

**GET topup-wallet**

<!-- shape: wallet.getTopupSummary -->
```json
{ "balance": 5000, "credited": 9000, "debited": 4000, "pendingRequests": 2500 }
```

**GET ledgers** return `[`[WalletEntry](#walletentry)`]`. Optional ★ `type`, `source`, `from` and `to` serve the demo's All Transaction screen.

**POST conversions**: body `{ "amount": 500 }`. The GET returns an array of the same shape.

<!-- shape: wallet.getConversions[0] -->
```json
{ "id": "CNV401", "memberId": "AYU100245", "amount": 1000, "date": "2026-10-27T05:00:00.000Z" }
```

**POST fund-requests**: JSON. Returns `201` and a [FundRequest](#fundrequest).

```json
{ "amount": 2500, "mode": "UPI", "utr": "UPI858795350" }
```

Errors (`422`): below ₹100; reference under 6 characters; reference already used.

**POST receipt** ★: `multipart/form-data` with a `file` (JPG, PNG or PDF, at most 2 MB), after the request was created. Returns the [FundRequest](#fundrequest) with its `receiptUrl`. A second upload replaces the first; `409` once the request is reviewed.

**POST transfers**: moves top-up funds to another member.

```json
{ "toId": "AYU100247", "amount": 500, "remark": "Product purchase" }
```

<!-- shape: wallet.getTransfers[0] -->
```json
{
  "id": "TRF881", "fromId": "AYU100245", "toId": "AYU100247", "toName": "Gaurav Jaiswal",
  "amount": 500, "date": "2026-11-11T05:00:00.000Z", "remark": "Product purchase"
}
```

The GET lists transfers **sent**, as the frontend does; ★ `direction` = `received` or `all` gives the others. ★ `fromName` and `direction` in each row. Errors: `404` "Member not found"; `422` "You cannot transfer to your own ID", "Insufficient wallet balance", or an amount of zero or less.

**POST withdrawals**: body `{ "amount": 2000 }`. Returns `201` and a [Withdrawal](#withdrawal). Errors (`422`): "Minimum withdrawal is ₹500"; "Complete your KYC before requesting a withdrawal"; "Insufficient wallet balance"; no bank account.

### 8.9 Activation

| Method | Path | Role | Replaces |
| --- | --- | --- | --- |
| GET | `/members/{memberId}/activatable` | USER | `activationService.getActivatable` |
| GET | `/members/{memberId}/activations` | USER | `activationService.getMyActivations` |
| POST | `/members/{memberId}/activations` | USER | `activationService.activate` |

Permission: `id:activate`.

**GET activatable**: free IDs the member may activate, including their own.

<!-- shape: activatable -->
```json
[
  { "id": "AYU100246", "name": "Jyoti Maurya", "mobile": "9637395761", "sponsorId": "AYU100245", "position": "left", "joinedAt": "2026-04-29T05:00:00.000Z", "status": "inactive" }
]
```

**POST activations**: body `{ "targetId": "AYU100258", "packageId": "starter" }`. Returns `201` and an [Activation](#activation). The GET returns activations this member **paid for**.

Errors: `403` "You can activate your own ID or an ID in your downline only"; `409` "AYU100258 is already active"; `422` "Select a package" or "Insufficient top-up wallet balance".

---

### Admin endpoints

Every endpoint from here on requires `ROLE_ADMIN`. Every write is recorded in the audit log.

### 8.10 Admin dashboard

| Method | Path | Permission | Replaces |
| --- | --- | --- | --- |
| GET | `/admin/dashboard` | `admin:dashboard` | `adminService.getDashboard` |

<!-- shape: admin.getDashboard -->
```json
{
  "cards": {
    "income": { "total": 407345, "today": 0 },
    "spend": { "total": 32584, "today": 6222 },
    "withdrawalToday": 6222,
    "registrationsToday": 0,
    "paidToday": 0,
    "freeToday": 0,
    "totalMembers": 82,
    "activeMembers": 60,
    "inactiveMembers": 22,
    "blockedMembers": 0,
    "requestedWithdrawal": 59750,
    "paidWithdrawal": 34300,
    "unpaidWithdrawal": 25450,
    "unrequestedWithdrawal": 115945
  },
  "turnover": {
    "month": [ { "label": "Jul", "value": 61980 } ],
    "week": [ { "label": "1 Nov", "value": 26695 } ]
  },
  "orders": { "series": [ { "label": "Jul", "value": 2 } ], "current": 8, "previous": 8 },
  "regions": [ { "label": "West Bengal", "value": 16 } ],
  "yearly": {
    "2026": { "joinings": 82, "activations": 60, "activationAmount": 382500, "orders": 23, "sales": 24845, "bv": 12580, "payouts": 32584, "incomes": 129728, "rewards": 25 }
  },
  "pending": { "joinRequests": 3, "kyc": 31, "withdrawals": 7, "fundRequests": 5, "orders": 5, "deliveries": 0, "rewards": 3, "tickets": 5, "enquiries": 2 },
  "recentMembers": []
}
```

| Field | Definition |
| --- | --- |
| `cards.income` | Turnover: DP of paid, non-cancelled orders plus activation amounts |
| `cards.spend` | Net amount of approved withdrawals |
| `cards.requestedWithdrawal` | All withdrawals not rejected |
| `cards.unrequestedWithdrawal` | Total of all income wallet balances |
| `turnover.month` / `week` | Last 6 months / last 8 weeks (Monday to Sunday), oldest first |
| `regions` | Members by state: the top four, then "Other" |
| `yearly` | Current year and the two before it. **All three keys must be present**, with zeros if empty. |
| `recentMembers` | The six newest [Member](#member) rows |
| `pending.orders` | Paid orders that have not been shipped |
| ★ `cards.deductions` | `{ "total": 0, "today": 0 }`: TDS and admin charges taken from incomes, the demo's "TDS & Admin" tile |

### 8.11 Members, access and KYC

| Method | Path | Permission | Replaces |
| --- | --- | --- | --- |
| GET | `/admin/members` | `members:view` | `adminService.getMembers` |
| GET | `/admin/members/{memberId}` | `members:view` | `adminService.getMember` |
| POST | `/admin/members` | `members:create` + `members:credentials` | `adminService.createMember` |
| PATCH | `/admin/members/{memberId}` | `members:edit` | `adminService.updateMember` |
| POST | `/admin/members/{memberId}/password` | `members:credentials` | `adminService.resetPassword` |
| PUT | `/admin/members/{memberId}/restrictions` | `members:access` | `adminService.setRestrictions` |
| PUT | `/admin/members/{memberId}/status` | `members:access` | `adminService.setMemberStatus` |
| GET | `/admin/join-requests` | `join-requests:review` | `adminService.getJoinRequests` |
| POST | `/admin/join-requests/{id}/approve` | `join-requests:review` + `members:create` | `adminService.approveJoinRequest` |
| POST | `/admin/join-requests/{id}/reject` | `join-requests:review` | `adminService.rejectJoinRequest` |
| GET | `/admin/kyc` | `kyc:review` | `adminService.getKycRequests` |
| PUT | `/admin/kyc/{memberId}` | `kyc:review` | `adminService.reviewKyc` |

**GET `/admin/members`**: optional ★ `q`, `status` (`active` or `inactive`), `kycStatus`, `blocked`. Returns `[`[AdminMember](#adminmember)`]`.

**POST `/admin/members`**: a blank password is generated. `sponsorId` may be blank or the company ID.

```json
{
  "profile": {
    "name": "Test Person", "email": "test@example.com", "mobile": "9811012345", "dob": "1990-01-01", "gender": "Male",
    "address": "", "city": "Lucknow", "state": "Uttar Pradesh", "pincode": "226001", "pan": "",
    "sponsorId": "AYU100245", "position": "left",
    "bank": { "accountName": "", "accountNumber": "", "ifsc": "", "bankName": "", "branch": "" },
    "nominee": { "name": "", "relation": "" }
  },
  "login": { "password": "", "mustChangePassword": true }
}
```

Returns `201`. `member` is an [AdminMember](#adminmember), shortened here. The password appears only in this response.

<!-- top: admin.createMember -->
```json
{
  "member": { "id": "AYU100327" },
  "credentials": { "memberId": "AYU100327", "password": "Start@1234", "mustChangePassword": true }
}
```

Errors (`422`): unknown sponsor; no placement side; name too short; "Email or mobile is already used by …"; password under 8 characters. If anything fails, nothing is created.

**PATCH `/admin/members/{memberId}`**: any fields from `profile` above except `sponsorId` and `position`. Returns an [AdminMember](#adminmember). A changed bank account should show the admin a warning if that member's bank KYC was approved.

**POST password**: body is the `login` object above. Ends the member's sessions.

```json
{ "memberId": "AYU100327", "password": "Kp7@mxQ2vd", "mustChangePassword": true }
```

**PUT restrictions**: body `{ "login": false, "payout": true, "withdrawal": false }`. Returns an [AdminMember](#adminmember).

**PUT status**: body `{ "status": "active" }` or `"inactive"`. Changes status only: no package, BV or payment. Returns an [AdminMember](#adminmember).

**GET join-requests** returns `[`[JoinRequest](#joinrequest)`]`.

**POST approve**: body is the `login` object. Returns the same as creating a member, plus `request` (a [JoinRequest](#joinrequest) with `status: "approved"` and `memberId`). Error: `409` "This request has already been reviewed".

**POST reject**: body `{ "remark": "Could not verify identity" }`. Returns the [JoinRequest](#joinrequest).

**GET `/admin/kyc`**: optional ★ `status`. Returns `[`[Member](#member)`]` for everyone whose `kycStatus` is not `not_uploaded`.

**PUT `/admin/kyc/{memberId}`**: applies to every pending document, or only to `documentId` ★ if given. Returns the [Member](#member).

```json
{ "status": "rejected", "documentId": "pan", "remark": "Image is not readable" }
```

### 8.12 Catalog, inventory and orders

| Method | Path | Permission | Replaces |
| --- | --- | --- | --- |
| GET | `/admin/products` | `products:manage` | `adminService.getProducts` |
| POST | `/admin/products` | `products:manage` | `adminService.saveProduct` (new) |
| PUT | `/admin/products/{productId}` | `products:manage` | `adminService.saveProduct` (existing) |
| POST | `/admin/products/{productId}/toggle` | `products:manage` | `adminService.toggleProduct` |
| POST | `/admin/products/{productId}/image` ★ | `products:manage` | – |
| GET | `/admin/products/{productId}/batches` ★ | `products:manage` | – |
| POST | `/admin/products/{productId}/batches` ★ | `products:manage` | – |
| PATCH | `/admin/batches/{batchId}` ★ | `products:manage` | – |
| GET | `/admin/inventory/alerts` ★ | `products:manage` | – |
| POST, PUT | `/admin/categories`, `/admin/categories/{id}` ★ | `products:manage` | – |
| GET | `/admin/orders` | `orders:manage` | `adminService.getOrders` |
| PUT | `/admin/orders/{orderId}/status` | `orders:manage` | `adminService.updateOrderStatus` |
| GET | `/admin/orders/{orderId}/invoice` ★ | `orders:manage` | – |

**POST / PUT products**: numbers may arrive as strings, because the form sends them that way.

```json
{ "name": "Tulsi Immunity Syrup", "category": "health-care", "size": "200 ml", "mrp": "450", "dp": "300", "bv": "150", "stock": "120", "description": "Ayurvedic blend of five tulsi varieties." }
```

Returns a [Product](#product). New products start with rating 0, visible and not a best seller. Error: `422` "DP cannot be higher than MRP".

- **Stock without batches.** The current form edits one stock number. An increase goes into an "opening" batch with no expiry; a decrease is taken from the earliest expiry. Use the batch endpoints for proper expiry tracking.
- **Lost updates.** The form sends back the stock it loaded, which could undo sales made since. The form returns every field it received, so including `version` in the product lets the server answer `409` "This product has changed. Reload and try again."

**POST toggle** flips visibility and returns the [Product](#product).

**POST batches** ★

```json
{ "batchNo": "TIS-2612", "mfgDate": "2026-12-01", "expiryDate": "2028-11-30", "receivedQty": 200, "costPrice": 140 }
```

Returns `201`. The GET returns an array of the same shape.

```json
{ "id": 41, "productId": "p101", "batchNo": "TIS-2612", "mfgDate": "2026-12-01", "expiryDate": "2028-11-30", "receivedQty": 200, "availableQty": 200, "reservedQty": 0, "costPrice": 140, "status": "active" }
```

**PATCH batches** ★: adjusts stock (`{ "adjustQty": -3, "note": "Damaged" }`) or recalls a batch (`{ "status": "recalled", "note": "Quality issue" }`). `note` is required.

**GET inventory/alerts** ★: `expiringInDays` defaults to 90.

```json
{
  "lowStock": [ { "productId": "p603", "name": "Natural Laundry Liquid", "stock": 0, "reorderLevel": 10 } ],
  "expiring": [ { "batchId": 41, "productId": "p101", "name": "Tulsi Immunity Syrup", "batchNo": "TIS-2412", "expiryDate": "2027-02-28", "availableQty": 15 } ]
}
```

**GET `/admin/orders`**: optional ★ `status`, `memberId`, `includePending`. Returns `[`[Order](#order)`]`.

**PUT order status**: `status` is `shipped`, `delivered` or `cancelled`; `courier`, `trackingNo` and `reason` ★ are optional. Returns the [Order](#order).

```json
{ "status": "shipped", "courier": "India Post", "trackingNo": "EL123456789IN" }
```

Error: `409` for a change not allowed in [5.9](#59-orders). The UI's dropdown lets an admin pick `delivered` straight from `processing`, so the server accepts that and records both steps.

### 8.13 Withdrawals, fund requests and payouts

| Method | Path | Permission | Replaces |
| --- | --- | --- | --- |
| GET | `/admin/withdrawals` | `withdrawals:review` | `adminService.getWithdrawals` |
| PUT | `/admin/withdrawals/{id}/review` | `withdrawals:review` | `adminService.reviewWithdrawal` |
| GET | `/admin/fund-requests` | `fund-requests:review` | `adminService.getFundRequests` |
| PUT | `/admin/fund-requests/{id}/review` | `fund-requests:review` | `adminService.reviewFundRequest` |
| GET | `/admin/payouts` | `payouts:manage` | `adminService.getPayouts` |
| POST | `/admin/payouts/release` | `payouts:manage` | `adminService.releasePayouts` |
| GET | `/admin/payouts/upcoming` | `payouts:manage` | `adminService.getUpcomingPayments` |
| GET | `/admin/incomes` | `payouts:manage` | `adminService.getIncomes` |
| POST | `/admin/incomes/bonanza` ★ | `payouts:manage` | – |
| GET | `/admin/transactions` | `transactions:view` | `adminService.getTransactions` |
| GET | `/admin/matching` ★ | `payouts:manage` | – |
| GET | `/admin/closings` ★ | `payouts:manage` | – |
| POST | `/admin/closings/preview` ★ | `payouts:manage` | – |
| POST | `/admin/closings/run` ★ | `payouts:manage` | – |

**GET withdrawals / fund-requests**: optional ★ `status`; withdrawals also `memberId`, `from` and `to` (the day it was paid or rejected, or requested while pending). Return `[`[Withdrawal](#withdrawal)`]` and `[`[FundRequest](#fundrequest)`]`.

**PUT withdrawal review**

```json
{ "status": "approved", "remark": null, "utr": "HDFCN52026122612345" }
```

Returns the [Withdrawal](#withdrawal). `utr` ★ should be the bank's real reference. The admin page asks for it. Without one, the server stores a generated `PAY…` reference. A `remark` is required to reject. Error: `409` if already reviewed.

**PUT fund request review**: body `{ "status": "approved", "remark": null }`. Approval credits the top-up wallet. Returns the [FundRequest](#fundrequest). Error: `409` if already reviewed.

**GET payouts**: every income plus totals. `incomes` holds [Income](#income) rows with `memberName`.

<!-- top: admin.getPayouts -->
```json
{
  "incomes": [],
  "totals": { "gross": 139529, "tds": 2791, "adminCharge": 7010, "net": 129728, "unpaid": 3719 }
}
```

**POST release**: credits unpaid incomes to income wallets, skipping members on hold. Returns `{ "released": 12 }`, plus ★ `held`. Both count incomes. Rank awards are marked paid but credit nothing. Accepts an `Idempotency-Key`.

**GET upcoming**: one row per member with money due, largest first. `id` is the member ID.

<!-- shape: admin.getUpcomingPayments -->
```json
[
  { "id": "AYU100293", "memberName": "Swati Kumar", "mobile": "9660001102", "bank": null, "unpaidIncome": 0, "incomeCount": 0, "pendingWithdrawal": 5500, "onHold": false, "total": 5500 }
]
```

`bank` is a string such as `"HDFC Bank · 50100234567812"`, or null.

**GET incomes**: optional ★ `type`, `status`, `memberId`. Returns [Income](#income) rows with `memberName`.

**GET matching** ★: every member's closings, for the demo's Binary Income screen. The rows of [the member endpoint](#82-user-dashboard-profile-and-support) plus `memberId` and `memberName`. Optional `memberId`, `from`, `to`.

**POST bonanza** ★: creates one unpaid income per member (at most 1,000). If any ID is unknown, nobody is paid (`404`). Accepts an `Idempotency-Key`. Returns `201` and the [Income](#income) rows.

```json
{ "memberIds": ["AYU100245"], "gross": 1500, "description": "Diwali Bonanza, top performer reward" }
```

**GET transactions**: every wallet movement in the company, newest first. Optional ★ `category`, `memberId`, `from`, `to`.

<!-- shape: admin.getTransactions -->
```json
[
  { "id": "FR2301", "ref": "FR2301", "date": "2026-12-26T05:00:00.000Z", "memberId": "AYU100304", "memberName": "Manish Tripathi", "category": "Fund added", "description": "NEFT · UPI619989170", "type": "credit", "amount": 1900 }
]
```

`category` is one of `Income`, `Fund added`, `Withdrawal`, `Transfer`, `Purchase`, `Income to top-up`, `Activation`, or `Adjustment` ★ for opening balances and corrections. Transfers and conversions give two rows, with `-D` and `-C` added to the reference. A returned withdrawal or order refund has `-R`.

**POST closings/preview** ★: calculates a closing without saving it, so the admin can check the total before money is committed. It also works for the current period and before the plan is confirmed.

```json
{ "type": "weekly", "periodStart": "2026-12-14" }
```

```json
{ "type": "weekly", "periodStart": "2026-12-14", "periodEnd": "2026-12-20", "members": 42, "matchedBv": 18400, "gross": 18400, "cappedAmount": 0, "periodSales": 61200, "payoutPercent": 30.1 }
```

**POST closings/run** ★ takes the same body and saves the result. It is for re-running a failed closing. Errors: `409` if the period is already closed, an earlier one is still open, or the plan is not confirmed; `422` if it has not ended. **GET closings** ★ lists past runs with `status` (`done` or `failed`) and `finishedAt`, using the same fields. `matchedBv` is 0 for monthly closings, and `payoutPercent` is null when nothing was sold.

### 8.14 Network, activation, ranks, support and settings

#### 8.14.1 Genealogy

Permission: `genealogy:view`.

| Method | Path | Query | Replaces |
| --- | --- | --- | --- |
| GET | `/admin/genealogy/roots` | – | `adminService.getTreeRoots` |
| GET | `/admin/genealogy/{memberId}` | `depth` (default 3, max 5) | `adminService.getTree` |
| GET | `/admin/genealogy/{memberId}/levels` | ★ `from`, `to` | `adminService.getLevelWise` |
| GET | `/admin/genealogy/{memberId}/bv-summary` ★ | – | – |

**Roots**, largest team first:

<!-- shape: admin.getTreeRoots -->
```json
[ { "id": "AYU100245", "name": "Arjun Mehta", "size": 48 } ]
```

**Tree** returns a [TreeNode](#treenode). **BV summary** ★ returns the same shape as [the member endpoint](#83-genealogy-and-team). **Levels** wraps the member-side level list:

<!-- top: admin.getLevelWise -->
```json
{
  "member": { "id": "AYU100245", "name": "Arjun Mehta" },
  "levels": [ { "level": 1, "total": 2, "active": 1, "inactive": 1, "members": [] } ]
}
```

#### 8.14.2 Activation and kit delivery

Permission: `activations:manage`.

| Method | Path | Replaces |
| --- | --- | --- |
| GET | `/admin/activations` | `adminService.getActivations` |
| POST | `/admin/activations` | `adminService.activateMember` |
| PUT | `/admin/activations/{id}/delivery` | `adminService.updateDelivery` |

**GET**: optional ★ `packageId`, `memberId`, `deliveryStatus`, `from`, `to` (activation date). Returns `[`[Activation](#activation)`]`.

**POST**: `mode` is `Admin`, `Cash`, `UPI` or `Bank Transfer`. It records how the member paid; no wallet is debited. Returns `201` and an [Activation](#activation). Error: `409` if already active.

```json
{ "memberId": "AYU100246", "packageId": "starter", "mode": "Admin" }
```

**PUT delivery**: body `{ "status": "dispatched" }` (`pending`, `dispatched` or `delivered`). Returns the [Activation](#activation).

#### 8.14.3 Ranks

Permission: `ranks:manage`.

| Method | Path | Replaces |
| --- | --- | --- |
| GET | `/admin/ranks` | `adminService.getRankAchievers` |
| PUT | `/admin/ranks/{level}` ★ | – |

**GET** returns all 15 ranks. `achievers` holds [Member](#member) rows whose **current** rank is this one.

<!-- top: admin.getRankAchievers[0] -->
```json
[
  {
    "level": 1, "name": "AYU-Spark", "qualifyDp": 2500, "selfBv": 500, "promoBv": 7000,
    "growthBonus": 1000, "maintBv": 1500, "maintBonus": 1000, "gift": "Coffee Mug", "giftIcon": "Coffee",
    "achievers": []
  }
]
```

**PUT** takes the same fields without `level` and `achievers`. `qualifyDp` may be null. Amounts are whole rupees. Changes apply to future promotions and closings only. Returns the rank.

#### 8.14.4 Reward delivery

Permission: `rewards:manage`.

| Method | Path | Replaces |
| --- | --- | --- |
| GET | `/admin/rewards` | `adminService.getRewards` |
| POST | `/admin/rewards/{id}/deliver` | `adminService.deliverReward` |

**Deliver**: body `{ "remark": "Handed over at branch" }`. Error: `409` "This reward is already delivered". Both return this shape (the GET as an array):

<!-- shape: admin.getRewards[0] -->
```json
{
  "id": "RWD615", "memberId": "AYU100311", "memberName": "Arvind Mishra", "rankLevel": 1, "rankName": "AYU-Spark",
  "gift": "Coffee Mug", "achievedAt": "2026-12-13T05:00:00.000Z", "status": "pending", "deliveredAt": null, "remark": null
}
```

#### 8.14.5 Support tickets

Permission: `support:manage`.

| Method | Path | Replaces |
| --- | --- | --- |
| GET | `/admin/tickets` | `adminService.getTickets` |
| POST | `/admin/tickets/{id}/reply` | `adminService.replyTicket` |

**Reply**: body `{ "reply": "Approved today." }`. Marks the ticket resolved and returns the [Ticket](#ticket). A later reply replaces the first; a blank one is refused (`422`). The GET accepts optional ★ `kind` and `status`.

#### 8.14.6 Enquiries

Permission: `enquiries:manage`.

| Method | Path | Replaces |
| --- | --- | --- |
| GET | `/admin/enquiries` | `adminService.getEnquiries` |
| POST | `/admin/enquiries/{id}/reply` | `adminService.replyEnquiry` |

**Reply**: body `{ "reply": "Our team called and shared the details." }`. The reply may be blank to resolve without a note. It is a note for the office: **nothing is sent to the visitor.** Returns the [Enquiry](#enquiry).

#### 8.14.7 Masters and settings

Permission: `masters:manage`. `{kind}` is `banks`, `countries`, `states` or `cities`.

| Method | Path | Replaces |
| --- | --- | --- |
| GET | `/admin/masters` | `adminService.getMasters` |
| POST | `/admin/masters/{kind}` | `adminService.saveMaster` (new) |
| PUT | `/admin/masters/{kind}/{id}` | `adminService.saveMaster` (existing) |
| POST | `/admin/masters/{kind}/{id}/toggle` | `adminService.toggleMaster` |
| GET, PUT | `/admin/settings` ★ | – |
| GET, POST | `/admin/packages` ★ | `adminService.getPackages`, `savePackage` |
| PUT | `/admin/packages/{id}` ★ | `adminService.savePackage` |
| GET | `/admin/audit-log` ★ | – |

<!-- shape: admin.getMasters -->
```json
{
  "countries": [ { "id": "IN", "name": "India", "code": "+91", "active": true } ],
  "states": [ { "id": "ST101", "name": "Uttar Pradesh", "countryId": "IN", "active": true } ],
  "cities": [ { "id": "CT201", "name": "Lucknow", "stateId": "ST101", "active": true } ],
  "banks": [
    { "id": "BNK1", "bankName": "State Bank of India", "accountName": "Ayuvexa Lifecare Pvt. Ltd.", "accountNumber": "39876543210", "ifsc": "SBIN0001234", "branch": "Hazratganj, Lucknow", "upi": "ayuvexa@sbi", "active": true }
  ]
}
```

Saving and toggling take and return one record of the matching shape, without `id` when creating (`201`). Saving does not change `active`; toggling does. Errors (`422`): missing name; duplicate name within the same parent; invalid account number (9 to 18 digits) or IFSC. There is no delete: records are switched off, because members and orders may refer to them.

**GET / PUT settings** ★ use the keys in [5.12](#512-settings). PUT takes only the keys to change, all or none, and returns all of them. A rate change applies from the next closing. Send numbers and booleans, not text; `null` removes a cap. Rates such as `income.tds_rate` are fractions from 0 to 0.5, percentages go from 0 to 100. Anything outside its range is refused with `422`.

```json
{ "plan.confirmed": true, "matching.percent": 10, "matching.frequency": "WEEKLY", "matching.weekly_cap": 5000, "direct.percent": 5, "income.tds_rate": 0.02, "withdrawal.min": 100 }
```

`level.percents` is a list. `level.enabled`, `pool.enabled` and `royalty.enabled` need a `payout.limit_pct`, which can be sent in the same request.

**Packages** ★ have `id` (made from the name), `name`, `amount`, `bv`, `pv`, `directBonus`, `weeklyCap`, `active` and `items`. To save, `items` is `[{ "productId": "p102", "qty": 2 }]` and replaces the whole content. A PUT changes only the fields it contains. **Audit log** ★ accepts `entity`, `user`, `from` and `to`, and returns the newest 1,000 matches. Bank account numbers show only their last four digits:

```json
[ { "id": 901, "user": "ADMIN", "action": "withdrawal.approve", "entity": "withdrawal", "entityId": "WDR3306", "before": { "status": "pending" }, "after": { "status": "approved" }, "at": "2026-12-26T05:00:00.000Z" } ]
```

---

## 9. Frontend integration

**Done.** All pages use the API; the browser's mock database is gone.

1. **Services** call the endpoints in the "Replaces" columns. Money requests carry an `Idempotency-Key`, which is repeated only if the reply was lost.
2. **KYC:** members upload the file itself. The admin sees each document before approving or rejecting, and gives a reason for a rejection.
3. **Checkout:** wallet, online (card, UPI, netbanking) or both. The cart is emptied once the order is confirmed or, after a `202`, once the money is with Razorpay. If the payment window is closed, the next attempt pays the same order. Prices are refreshed when the cart opens.
4. **Plan values** (ranks, packages, categories, rates) come from `/config`. The seven income types stay in the code, because menus and routes are built from them.
5. **Withdrawals:** the admin sees the member's bank account and enters the bank reference. Rejected fund requests have a reason.
6. **Sign-out** calls `/auth/logout`. Demo logins and demo member IDs are removed from the pages.

**Still open**

7. Sync the cart between devices with `/cart/merge`.
8. Add screens for the other ★ admin features: batches, settings, rank editing, packages, closing preview, matching report, audit log.
9. Add a receipt upload to the fund request form, show it to the reviewing admin, and add a photo upload to the ID card. `FilePreview` shows such private files; a plain `<img src>` gets `401`.
10. Show pending online payments in the member's order list (`includePending=true`).
11. In production, send `/api` to the backend: enable the block in `frontend/nginx.conf`, or use a load balancer.

---

## 10. Screen coverage

Blank or nearly blank screens are marked **(blank)**; their design comes from the frontend or standard practice.

Every screen was compared with the built API, column by column. What the screens show and the API leaves out on purpose is listed [at the end](#left-out-on-purpose).

### Admin screens (`ADMIN_SCREEN.docx`)

| # | Screen | Covered by |
| --- | --- | --- |
| 1 | Home; charts are dummy data | `GET /admin/dashboard` |
| 2 | Reward Achievers **(blank)** | `GET /admin/ranks` |
| 3 | Activation Report **(blank)** | `GET /admin/activations` |
| 4 | Fund Rejected | `GET /admin/fund-requests?status=rejected` |
| 5 | Fund Approve | `GET /admin/fund-requests`, `PUT .../review`, `GET /members/{id}/fund-requests/{requestId}/receipt` |
| 6 | Manage Bank | `/admin/masters/banks` |
| 7, 8, 9 | Manage City, Country, State | `/admin/masters/{kind}` |
| 10 | Binary Income | `GET /admin/matching`: LCF and RCF are `leftBv` and `rightBv`, Pairs is `matchedBv`, LPCF and RPCF are `carryLeft` and `carryRight` |
| 11 | Direct Income | `GET /admin/incomes?type=direct-referral`. The bonus is paid on BV, so `baseBv` takes the place of Package Amount. |
| 12 | Level Income | Not requested and not in the company plan |
| 13 | Deliver Reward **(blank)** | `/admin/rewards` |
| 14 | Member Activation Report **(blank)** | `GET /admin/activations` |
| 15 | Edit Member Profile | `PATCH /admin/members/{id}`. Security question, MICR and payment mode are dropped as obsolete. |
| 16 | Block Member | `PUT /admin/members/{id}/restrictions` |
| 17 | Member Genealogy | `GET /admin/genealogy/{id}` |
| 18 | Level Downline **(blank)** | `GET /admin/genealogy/{id}/levels` |
| 19 | Member Report **(blank)** | `GET /admin/members` |
| 20 | Make Payment | `/admin/withdrawals`, `/admin/payouts/release` |
| 21 | Paid Payment **(blank)** | `GET /admin/withdrawals?status=approved` and `?status=rejected`, with `from` and `to` |
| 22 | All Transaction **(blank)** | `GET /admin/transactions` |
| 23 | Running Income **(blank)** | `GET /admin/incomes?status=unpaid` |
| 24 | Upcoming Payout | `GET /admin/payouts/upcoming` |
| 25 | Package Delivered Report | `/admin/activations`, `PUT .../delivery` |
| 26, 27, 28 | KYC Documents **(blank)**, Rejected, Verified **(blank)** | `/admin/kyc` |
| 29, 30 | Complaints, Suggestions | `/admin/tickets?kind=...`. Tickets are resolved, not deleted. |
| 31 | View Enquiry | `/admin/enquiries` |

### User screens (`USER_SCREEN.docx`)

| # | Screen | Covered by |
| --- | --- | --- |
| 1 | Home | `GET /members/{id}/dashboard` |
| 2 | Home, lower half: "Dummy Box" template cards **(blank)** | Not needed |
| 3, 6 | Edit Profile, My Profile | `PATCH` and `GET /members/{id}` |
| 4 | ID Card | `GET /members/{id}`, `GET` and `POST .../photo` |
| 5 | Upload KYC | `POST /members/{id}/kyc/{documentId}` |
| 7 | Welcome Letter | `GET /members/{id}` and the dashboard's `package` |
| 8 | Wallet Request | `/members/{id}/fund-requests`, `.../{requestId}/receipt` |
| 9 | Top-up Wallet Statement | `GET /members/{id}/topup-wallet/ledger` |
| 10 | Top-up Fund Transfer | `/members/{id}/transfers?direction=all` |
| 11 | Income To Activation **(blank)** | `/members/{id}/conversions` |
| 12 | Binary Income | `GET /members/{id}/matching` |
| 13 | Direct Income | `GET /members/{id}/incomes?type=direct-referral` |
| 14 | Level Income | Not requested and not in the company plan |
| 15 | Current Income **(blank)** | `GET /members/{id}/incomes?status=unpaid` |
| 16 | My Genealogy | `GET /team/tree/{rootId}` |
| 17 | Level Downline | `GET /members/{id}/levels` |
| 18 | My Referral Link | Built in the browser from the member ID |
| 19, 20, 21 | Paid, Unpaid and all Direct Members | `GET /members/{id}/direct?status=active`, `?status=inactive`, or neither |
| 22 | Buy Now / Activation | `/members/{id}/activations` |
| 23 | Withdrawal Request | `/members/{id}/withdrawals` |
| 24 | All Transaction **(blank)** | `GET .../wallet/ledger` |
| 25 | Income Statement | `GET /members/{id}/wallet/ledger` |
| 26 | Reward Status | `GET /members/{id}/rewards` |
| 27, 28 | My Complaint, My Suggestion | `/members/{id}/tickets` |

### Left out on purpose

| Screen | Not in the API | Why |
| --- | --- | --- |
| Admin 6 | A list of bank names | The page manages the company's own accounts, as the React page does |
| Admin 7 to 9 | State code, country code | Nothing uses them. Countries have a dialling code. |
| Admin 6 to 9, 29 to 31 | Delete | Records are switched off or resolved, so that history stays complete |
| Admin 15, user 3 | Title, security question, MICR, payment mode and details, choosing a country | Obsolete, or always India |
| User 6 | The password in plain text | A security risk. Passwords are stored so that nobody can read them. |
| Admin 20, user 23 | TDS as part of the withdrawal | TDS is taken from each income, before it reaches the wallet |
| Admin 31 | City | The enquiry form does not ask for it |
| User 1 | Flush pairs, company previous closing | Each closing shows `cappedAmount`; company totals are in `/admin/closings` |

Copy, CSV, Excel and Print are done by the browser from the same lists.

**Not in either document, designed from the frontend and standard e-commerce practice:** product catalogue, inventory batches, cart, checkout, orders, invoices, online payments, join requests and plan settings.

---

## 11. Suggested build order

Each phase can be tested against the matching frontend screens.

1. **Foundation:** security, errors, database migrations, seed data (ranks, categories, packages, first admin). The demo products, bank accounts and member are loaded only by the `local` profile.
2. **Members and binary tree:** join requests, spillover placement, BV propagation, BV summary, tree and team reports, KYC, restrictions.
3. **Wallets:** ledger, fund requests, transfers, conversions, withdrawals.
4. **Catalogue, orders and payments:** products, batches, cart, all three payment methods, Razorpay (mock mode first), webhook, refunds, invoices.
5. **Activation:** packages, ID activation, kit delivery.
6. **Compensation:** pair matching with caps and carry-forward, direct referral, ranks, payouts.
7. **Admin dashboard, reports and settings.**

The most valuable automated tests are for spillover placement, BV posting and reversal, matching (caps, carry-forward, re-runs and negative BV), verify and webhook arriving together, bad signatures, wallet balances under simultaneous requests, and access checks between members.
