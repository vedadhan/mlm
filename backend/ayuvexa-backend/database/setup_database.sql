-- Ayuvexa Lifecare: the complete database in one file, for an EMPTY PostgreSQL 16 database.
-- Generated from src/main/resources/db/migration by SetupScriptTest. Do not edit it; see database/README.md.
--
-- Run it as the user the application signs in with (DB_USERNAME), so that the user owns the tables:
--   psql -v ON_ERROR_STOP=1 -h HOST -U DB_USERNAME -d mlm -f setup_database.sql
-- It contains no demo data and no logins. Everything is undone if any statement fails.

BEGIN;

DO $$
BEGIN
  IF EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema = current_schema()) THEN
    RAISE EXCEPTION 'This database already has tables. The script only sets up an empty database.';
  END IF;
END $$;

-- ==================== V1__auth_and_members.sql ====================
-- Section 4.2 of MLM_ARCHITECTURE_AND_API_SPEC.md.
-- created_at and updated_at are added to every table by V6.

CREATE TABLE users (
  id                   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  username             VARCHAR(50)  NOT NULL UNIQUE CHECK (username = upper(username)), -- member code, or ADMIN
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
  email         VARCHAR(160) NOT NULL UNIQUE CHECK (email = lower(email)),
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

ALTER TABLE members ADD FOREIGN KEY (photo_file_id) REFERENCES stored_files(id);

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

-- ==================== V2__network_and_compensation.sql ====================
-- Section 4.3 of MLM_ARCHITECTURE_AND_API_SPEC.md.
-- created_at and updated_at are added to every table by V6.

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
                 ('retail-profit','direct-referral','matching-bonus','rank-award','growth-bonus','bonanza','monthly-growth')),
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
  active BOOLEAN NOT NULL DEFAULT TRUE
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

-- ==================== V3__catalog_cart_orders.sql ====================
-- Section 4.4 of MLM_ARCHITECTURE_AND_API_SPEC.md.
-- created_at and updated_at are added to every table by V6.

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
  payment_mode VARCHAR(25) NOT NULL,                      -- display text, e.g. Wallet + UPI
  status VARCHAR(12) NOT NULL CHECK (status IN ('PENDING','CONFIRMED','SHIPPED','DELIVERED','CANCELLED')),
  payment_due_at TIMESTAMPTZ,                             -- PENDING orders expire at this time
  ship_address VARCHAR(500) NOT NULL, ship_state VARCHAR(80), ship_pincode VARCHAR(6),
  courier VARCHAR(80), tracking_no VARCHAR(80),
  cancel_reason VARCHAR(255),
  activated_member BOOLEAN NOT NULL DEFAULT FALSE,        -- this order activated the ID
  CHECK (wallet_amount + gateway_amount = payable)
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
CREATE TABLE invoices (
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  invoice_no VARCHAR(16) NOT NULL UNIQUE,                 -- AYU/26-27/000123
  order_id BIGINT NOT NULL UNIQUE REFERENCES orders(id),
  issued_at TIMESTAMPTZ NOT NULL,
  taxable NUMERIC(14,2) NOT NULL, cgst NUMERIC(14,2) NOT NULL, sgst NUMERIC(14,2) NOT NULL,
  igst NUMERIC(14,2) NOT NULL, total NUMERIC(14,2) NOT NULL,
  snapshot JSONB NOT NULL                                 -- seller, buyer and lines as issued
);

-- ==================== V4__payments_and_wallets.sql ====================
-- Section 4.5 of MLM_ARCHITECTURE_AND_API_SPEC.md.
-- created_at and updated_at are added to every table by V6.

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
  type VARCHAR(6) NOT NULL CHECK (type IN ('INCOME','TOPUP')),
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

-- ==================== V5__masters_support_audit.sql ====================
-- Section 4.6 of MLM_ARCHITECTURE_AND_API_SPEC.md.
-- created_at and updated_at are added to every table by V6.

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

-- ==================== V6__sequences_timestamps_indexes.sql ====================
-- Sequences behind the public codes (AYU100245, ORD7102 and so on).
-- AYU100001 is the company itself, so members start after it.
CREATE SEQUENCE member_code_seq       START 100002;
CREATE SEQUENCE join_request_code_seq START 5001;
CREATE SEQUENCE member_rank_code_seq  START 601;
CREATE SEQUENCE income_code_seq       START 5001;
CREATE SEQUENCE activation_code_seq   START 9001;
CREATE SEQUENCE product_code_seq      START 701;
CREATE SEQUENCE order_code_seq        START 7001;
CREATE SEQUENCE wallet_txn_code_seq   START 1;
CREATE SEQUENCE wallet_topup_code_seq START 1;
CREATE SEQUENCE fund_request_code_seq START 2201;
CREATE SEQUENCE transfer_code_seq     START 801;
CREATE SEQUENCE conversion_code_seq   START 401;
CREATE SEQUENCE withdrawal_code_seq   START 3301;
CREATE SEQUENCE ticket_code_seq       START 1001;
CREATE SEQUENCE enquiry_code_seq      START 3001;
CREATE SEQUENCE state_code_seq        START 201;
CREATE SEQUENCE city_code_seq         START 201;
CREATE SEQUENCE bank_code_seq         START 1;

-- Audit timestamps on every table. A later migration that adds a table must declare
-- both columns and create the same trigger.
CREATE FUNCTION set_updated_at() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  NEW.updated_at := now();
  RETURN NEW;
END $$;

DO $$
DECLARE t text;
BEGIN
  FOR t IN
    SELECT table_name FROM information_schema.tables
    WHERE table_schema = current_schema() AND table_type = 'BASE TABLE' AND table_name <> 'flyway_schema_history'
  LOOP
    EXECUTE format('ALTER TABLE %I ADD COLUMN created_at TIMESTAMPTZ NOT NULL DEFAULT now(), ADD COLUMN updated_at TIMESTAMPTZ NOT NULL DEFAULT now()', t);
    EXECUTE format('CREATE TRIGGER trg_updated_at BEFORE UPDATE ON %I FOR EACH ROW EXECUTE FUNCTION set_updated_at()', t);
  END LOOP;
END $$;

-- Ledgers are corrected with a new row, never by editing or deleting an old one.
CREATE FUNCTION reject_ledger_change() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  RAISE EXCEPTION '% is append-only', TG_TABLE_NAME;
END $$;

CREATE TRIGGER trg_append_only BEFORE UPDATE OR DELETE ON bv_entries      FOR EACH ROW EXECUTE FUNCTION reject_ledger_change();
CREATE TRIGGER trg_append_only BEFORE UPDATE OR DELETE ON wallet_entries  FOR EACH ROW EXECUTE FUNCTION reject_ledger_change();
CREATE TRIGGER trg_append_only BEFORE UPDATE OR DELETE ON stock_movements FOR EACH ROW EXECUTE FUNCTION reject_ledger_change();
CREATE TRIGGER trg_append_only BEFORE UPDATE OR DELETE ON audit_log       FOR EACH ROW EXECUTE FUNCTION reject_ledger_change();

-- PostgreSQL does not index foreign keys by itself. These are the ones read by owner.
CREATE INDEX ix_auth_sessions_user    ON auth_sessions(user_id);
CREATE INDEX ix_bv_entries_member     ON bv_entries(member_id, posted_at);
CREATE INDEX ix_activations_member    ON activations(member_id, activated_at DESC);
CREATE INDEX ix_products_category     ON products(category_code);
CREATE INDEX ix_stock_movements_batch ON stock_movements(batch_id);
CREATE INDEX ix_order_batches_batch   ON order_item_batches(batch_id);
CREATE INDEX ix_order_history_order   ON order_status_history(order_id);
CREATE INDEX ix_orders_payment_due    ON orders(payment_due_at) WHERE status = 'PENDING';
CREATE INDEX ix_fund_requests_member  ON fund_requests(member_id, requested_at DESC);
CREATE INDEX ix_withdrawals_member    ON withdrawals(member_id, requested_at DESC);
CREATE INDEX ix_tickets_member        ON support_tickets(member_id);

-- ==================== V7__reference_data.sql ====================
-- Data every environment needs. Demo products, banks and members are in db/local.

-- Ranks from the company business plan (section 5.6).
INSERT INTO ranks (level, name, qualify_dp, self_bv, promo_bv, growth_bonus, maint_bv, maint_bonus, gift, gift_icon) VALUES
  (1, 'AYU-Spark', 2500, 500, 7000, 1000, 1500, 1000, 'Coffee Mug', 'Coffee'),
  (2, 'AYU-Crystel', 5000, 1000, 15000, 2500, 4500, 2500, 'T-Shirt', 'Shirt'),
  (3, 'AYU-Pearl', 10000, 1500, 50000, 5000, 12500, 5000, 'Company Bag', 'Backpack'),
  (4, 'AYU-Gold', NULL, 2500, 90000, 10000, 25000, 10000, 'Suit Length', 'Shirt'),
  (5, 'AYU-Elite', NULL, 3000, 180000, 20000, 50000, 20000, 'Mixer Grinder', 'CookingPot'),
  (6, 'AYU-Imperial', NULL, 4000, 450000, 40000, 100000, 40000, 'Water Heater', 'Flame'),
  (7, 'AYU-Master', NULL, 4000, 900000, 100000, 250000, 100000, 'Water Purifier', 'Droplets'),
  (8, 'AYU-Legend', NULL, 4000, 2000000, 200000, 550000, 200000, 'Refrigerator', 'Refrigerator'),
  (9, 'AYU-Emperor', NULL, 4500, 5000000, 400000, 1250000, 400000, 'Air Conditioner', 'AirVent'),
  (10, 'AYU-Grand Master', NULL, 5000, 10000000, 800000, 2700000, 800000, 'Trip 2N/3D (Gangtok)', 'Mountain'),
  (11, 'AYU-Amrit', NULL, 5000, 30000000, 1500000, 8000000, 1500000, 'Trip 2N/3D (Goa)', 'Palmtree'),
  (12, 'AYU-Shakti', NULL, 5000, 60000000, 3000000, 19000000, 3000000, 'Trip 2N/3D (Nepal)', 'MountainSnow'),
  (13, 'AYU-Tejas', NULL, 5000, 100000000, 5000000, 38500000, 5000000, 'Trip 2N/3D (Thailand)', 'Plane'),
  (14, 'AYU-Ojas', NULL, 5000, 200000000, 10000000, 76000000, 10000000, 'Trip 3N/4D (New York) with couple', 'Plane'),
  (15, 'AYU-Agni', NULL, 5000, 400000000, 20000000, 155000000, 20000000, 'Trip 4N/5D (Dubai) with couple', 'Plane');

INSERT INTO categories (code, name, icon, tone, sort_order) VALUES
  ('health-care', 'Health Care', 'HeartPulse', '#e7a93b', 1),
  ('skin-care', 'Skin Care', 'Sparkles', '#d98c7a', 2),
  ('hair-care', 'Hair Care', 'Wind', '#7a9bd9', 3),
  ('oral-care', 'Oral Care', 'Smile', '#5fb3b3', 4),
  ('agriculture-care', 'Agriculture Care', 'Sprout', '#6aa84f', 5),
  ('home-care', 'Home Care', 'House', '#8e7cc3', 6);

-- Placeholders until the company confirms its joining kits.
INSERT INTO activation_packages (code, name, amount, bv) VALUES
  ('starter', 'Starter Wellness Kit', 2500, 500),
  ('family', 'Family Care Kit', 5000, 1000),
  ('premium', 'Premium Lifecare Kit', 10000, 1500);

-- Defaults from section 5.12. An empty value means "no limit".
-- plan.confirmed stays false until the client confirms the percentages and caps.
INSERT INTO plan_settings (key, value) VALUES
  ('plan.confirmed', 'false'),
  ('matching.percent', '100'),
  ('matching.frequency', 'WEEKLY'),
  ('matching.daily_cap', ''),
  ('matching.weekly_cap', '5000'),
  ('matching.company_cap_pct', ''),
  ('direct.percent', '5'),
  ('direct.on_activation', 'true'),
  ('income.tds_rate', '0.02'),
  ('income.tds_rate_no_pan', '0.02'),
  ('income.admin_rate', '0.05'),
  ('withdrawal.min', '500'),
  ('withdrawal.charge_rate', '0.05'),
  ('withdrawal.kyc_policy', 'ALL'),
  ('activation.min_order_dp', '0'),
  ('order.payment_timeout_minutes', '15'),
  ('fund_request.min', '100');

INSERT INTO countries (code, name, dial_code) VALUES ('IN', 'India', '+91');

INSERT INTO states (code, name, country_code) VALUES
  ('ST101', 'Andhra Pradesh', 'IN'),
  ('ST102', 'Arunachal Pradesh', 'IN'),
  ('ST103', 'Assam', 'IN'),
  ('ST104', 'Bihar', 'IN'),
  ('ST105', 'Chhattisgarh', 'IN'),
  ('ST106', 'Delhi', 'IN'),
  ('ST107', 'Goa', 'IN'),
  ('ST108', 'Gujarat', 'IN'),
  ('ST109', 'Haryana', 'IN'),
  ('ST110', 'Himachal Pradesh', 'IN'),
  ('ST111', 'Jammu and Kashmir', 'IN'),
  ('ST112', 'Jharkhand', 'IN'),
  ('ST113', 'Karnataka', 'IN'),
  ('ST114', 'Kerala', 'IN'),
  ('ST115', 'Ladakh', 'IN'),
  ('ST116', 'Madhya Pradesh', 'IN'),
  ('ST117', 'Maharashtra', 'IN'),
  ('ST118', 'Manipur', 'IN'),
  ('ST119', 'Meghalaya', 'IN'),
  ('ST120', 'Mizoram', 'IN'),
  ('ST121', 'Nagaland', 'IN'),
  ('ST122', 'Odisha', 'IN'),
  ('ST123', 'Puducherry', 'IN'),
  ('ST124', 'Punjab', 'IN'),
  ('ST125', 'Rajasthan', 'IN'),
  ('ST126', 'Sikkim', 'IN'),
  ('ST127', 'Tamil Nadu', 'IN'),
  ('ST128', 'Telangana', 'IN'),
  ('ST129', 'Tripura', 'IN'),
  ('ST130', 'Uttar Pradesh', 'IN'),
  ('ST131', 'Uttarakhand', 'IN'),
  ('ST132', 'West Bengal', 'IN');

-- ==================== V8__pending_join_requests.sql ====================
-- One open request per email and per mobile number, even when two are submitted at the same moment.
CREATE UNIQUE INDEX ux_join_requests_email  ON join_requests(email)  WHERE status = 'PENDING';
CREATE UNIQUE INDEX ux_join_requests_mobile ON join_requests(mobile) WHERE status = 'PENDING';

-- ==================== V9__orders_and_payments.sql ====================
-- Invoice numbers must run without gaps within a financial year, so they come from a counter and not a sequence.
CREATE TABLE invoice_counters (
  financial_year VARCHAR(5) PRIMARY KEY,                  -- 26-27
  last_number INT NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE TRIGGER trg_updated_at BEFORE UPDATE ON invoice_counters FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE INDEX ix_payments_refund_pending ON payments(id) WHERE status = 'REFUND_PENDING';
CREATE INDEX ix_batches_sellable ON product_batches(product_id, expiry_date) WHERE status = 'ACTIVE';

-- ==================== V10__closings.sql ====================
-- Figures the administrator sees for each closing.
ALTER TABLE closing_runs
  ADD COLUMN matched_bv BIGINT NOT NULL DEFAULT 0,
  ADD COLUMN capped_amount NUMERIC(14,2) NOT NULL DEFAULT 0,
  ADD COLUMN period_sales NUMERIC(14,2) NOT NULL DEFAULT 0;

-- Two settings need a date: closings never go back before the plan was confirmed, and a new matching
-- frequency starts on the next Monday so that no day is paid twice.
CREATE TABLE setting_history (
  key        VARCHAR(60) NOT NULL REFERENCES plan_settings(key),
  starts_on  DATE NOT NULL,
  value      VARCHAR(255) NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  PRIMARY KEY (key, starts_on)
);
CREATE TRIGGER trg_updated_at BEFORE UPDATE ON setting_history FOR EACH ROW EXECUTE FUNCTION set_updated_at();

INSERT INTO setting_history (key, starts_on, value)
SELECT key, CASE key WHEN 'plan.confirmed' THEN (now() AT TIME ZONE 'Asia/Kolkata')::date ELSE DATE '2000-01-03' END, value
FROM plan_settings WHERE key IN ('plan.confirmed', 'matching.frequency');

-- A trigger, so that the date is right however the setting is changed.
CREATE FUNCTION record_dated_setting() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE today DATE := (now() AT TIME ZONE 'Asia/Kolkata')::date;
BEGIN
  INSERT INTO setting_history (key, starts_on, value)
  VALUES (NEW.key, CASE NEW.key WHEN 'plan.confirmed' THEN today ELSE date_trunc('week', today)::date + 7 END, NEW.value)
  ON CONFLICT (key, starts_on) DO UPDATE SET value = EXCLUDED.value;
  RETURN NULL;
END $$;

CREATE TRIGGER trg_dated_setting AFTER UPDATE ON plan_settings FOR EACH ROW
  WHEN (OLD.value IS DISTINCT FROM NEW.value AND NEW.key IN ('plan.confirmed', 'matching.frequency'))
  EXECUTE FUNCTION record_dated_setting();

CREATE INDEX ix_matching_closings_member ON matching_closings(member_id, run_id DESC);
CREATE INDEX ix_members_ranked ON members(rank_level) WHERE rank_level > 0;

-- ==================== V11__masters_and_support.sql ====================
CREATE SEQUENCE country_code_seq START 101;

CREATE INDEX ix_tickets_open   ON support_tickets(id) WHERE status = 'OPEN';
CREATE INDEX ix_enquiries_open ON enquiries(id) WHERE status = 'OPEN';

-- ==================== V12__ranks_count_delivered_orders.sql ====================
-- Ranks count an order only once it is delivered, because until then it can be cancelled for a full refund.
-- The totals without "rank_" still include every paid order and are used for matching.
ALTER TABLE members
  ADD COLUMN rank_self_bv  BIGINT NOT NULL DEFAULT 0,
  ADD COLUMN rank_self_dp  NUMERIC(14,2) NOT NULL DEFAULT 0,
  ADD COLUMN rank_left_bv  BIGINT NOT NULL DEFAULT 0,
  ADD COLUMN rank_right_bv BIGINT NOT NULL DEFAULT 0;

-- What counts so far. Orders count in the month of their delivery, everything else when it was posted.
CREATE TEMP TABLE counted ON COMMIT DROP AS
SELECT member_id, date_trunc('month', counted_at AT TIME ZONE 'Asia/Kolkata')::date AS month, SUM(bv) AS bv, SUM(dp_amount) AS dp
FROM (
  SELECT member_id, bv, dp_amount, posted_at AS counted_at FROM bv_entries WHERE source_type IN ('ACTIVATION', 'ADJUSTMENT')
  UNION ALL
  SELECT e.member_id, e.bv, e.dp_amount,
         COALESCE((SELECT max(h.changed_at) FROM order_status_history h WHERE h.order_id = o.id AND h.to_status = 'DELIVERED'), e.posted_at)
  FROM bv_entries e JOIN orders o ON o.code = e.source_ref
  WHERE e.source_type = 'ORDER' AND o.status = 'DELIVERED'
) AS entries GROUP BY 1, 2;

CREATE TEMP TABLE counted_above ON COMMIT DROP AS
WITH RECURSIVE up AS (
  SELECT m.parent_id AS id, m.position AS leg, c.month, c.bv FROM counted c JOIN members m ON m.id = c.member_id
  WHERE m.parent_id IS NOT NULL
  UNION ALL
  SELECT p.parent_id, p.position, up.month, up.bv FROM up JOIN members p ON p.id = up.id WHERE p.parent_id IS NOT NULL
)
SELECT id, month, COALESCE(SUM(bv) FILTER (WHERE leg = 'LEFT'), 0) AS left_bv,
       COALESCE(SUM(bv) FILTER (WHERE leg = 'RIGHT'), 0) AS right_bv
FROM up GROUP BY id, month;

UPDATE members m SET rank_self_bv = own.bv, rank_self_dp = own.dp
FROM (SELECT member_id, SUM(bv) AS bv, SUM(dp) AS dp FROM counted GROUP BY member_id) AS own WHERE own.member_id = m.id;

UPDATE members m SET rank_left_bv = team.left_bv, rank_right_bv = team.right_bv
FROM (SELECT id, SUM(left_bv) AS left_bv, SUM(right_bv) AS right_bv FROM counted_above GROUP BY id) AS team WHERE team.id = m.id;

-- Months are used only for the monthly growth bonus, which is a rank bonus. Days and weeks belong to matching.
DELETE FROM member_period_bv WHERE period_type = 'MONTH';
INSERT INTO member_period_bv (member_id, period_type, period_start, left_bv, right_bv)
SELECT id, 'MONTH', month, left_bv, right_bv FROM counted_above;

-- ==================== V13__partly_approved_kyc.sql ====================
-- Members with some documents approved and nothing pending or rejected were shown as "not uploaded",
-- so they disappeared from the KYC list after the approval.
UPDATE members m SET kyc_status = 'PARTIAL'
WHERE m.kyc_status = 'NOT_UPLOADED'
  AND EXISTS (SELECT 1 FROM kyc_documents k WHERE k.member_id = m.id AND k.is_current AND k.status = 'APPROVED');

-- ==================== V14__shopping_wallet_and_team_bonuses.sql ====================
-- Additions to the plan (specification section 5.14): the shopping wallet, repurchase and leadership bonuses,
-- package contents, a weekly cap per package and a limit on the total payout.

-- ---------- shopping wallet ----------
ALTER TABLE wallets ALTER COLUMN type TYPE VARCHAR(8);
ALTER TABLE wallets DROP CONSTRAINT wallets_type_check;
ALTER TABLE wallets ADD CONSTRAINT wallets_type_check CHECK (type IN ('INCOME','TOPUP','SHOPPING'));
CREATE SEQUENCE wallet_shopping_code_seq START 1;
INSERT INTO wallets (member_id, type) SELECT id, 'SHOPPING' FROM members;

ALTER TABLE orders ADD COLUMN shopping_amount NUMERIC(14,2) NOT NULL DEFAULT 0 CHECK (shopping_amount >= 0);
ALTER TABLE orders DROP CONSTRAINT orders_check;
ALTER TABLE orders ADD CONSTRAINT orders_check CHECK (wallet_amount + shopping_amount + gateway_amount = payable);
ALTER TABLE orders ALTER COLUMN payment_mode TYPE VARCHAR(40);      -- Shopping + Wallet + Netbanking

-- ---------- packages ----------
ALTER TABLE activation_packages
  ADD COLUMN direct_bonus NUMERIC(14,2) NOT NULL DEFAULT 0 CHECK (direct_bonus >= 0),  -- 0: direct.percent of the BV
  ADD COLUMN weekly_cap   NUMERIC(14,2) NOT NULL DEFAULT 0 CHECK (weekly_cap >= 0);    -- 0: matching.weekly_cap
UPDATE activation_packages SET pv = CASE code WHEN 'starter' THEN 100 WHEN 'family' THEN 200 ELSE 400 END
WHERE code IN ('starter', 'family', 'premium') AND pv = 0;

CREATE TABLE package_items (                              -- what one kit contains
  package_code VARCHAR(20) NOT NULL REFERENCES activation_packages(code),
  product_id   BIGINT NOT NULL REFERENCES products(id),
  qty          INT NOT NULL CHECK (qty > 0),
  created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
  PRIMARY KEY (package_code, product_id)
);
CREATE TRIGGER trg_updated_at BEFORE UPDATE ON package_items FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE activation_items (                           -- copied, so that later changes to a kit do not matter
  activation_id BIGINT NOT NULL REFERENCES activations(id),
  product_id    BIGINT NOT NULL REFERENCES products(id),
  name          VARCHAR(160) NOT NULL,
  qty           INT NOT NULL CHECK (qty > 0),
  created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
  PRIMARY KEY (activation_id, product_id)
);
CREATE TRIGGER trg_updated_at BEFORE UPDATE ON activation_items FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- ---------- bonuses ----------
ALTER TABLE incomes DROP CONSTRAINT incomes_type_check;
ALTER TABLE incomes ADD CONSTRAINT incomes_type_check CHECK (type IN
  ('retail-profit','direct-referral','matching-bonus','rank-award','growth-bonus','bonanza','monthly-growth',
   'leadership-bonus','repurchase-level','buyback-bonus','level-bonus','pool-bonus','royalty-bonus'));

-- What a period paid out above payout.limit_pct. The next closing makes up for it.
ALTER TABLE closing_runs ADD COLUMN payout_overrun NUMERIC(14,2) NOT NULL DEFAULT 0;
CREATE INDEX ix_incomes_date ON incomes(income_date);

INSERT INTO plan_settings (key, value) VALUES
  ('shopping.max_order_pct', '50'),
  ('shopping.income_share_pct', '10'),
  ('repurchase.level_pct', '50'),
  ('repurchase.levels', '10'),
  ('buyback.first_pct', '50'),
  ('buyback.next_pct', '25'),
  ('leadership.percent', '10'),
  ('payout.limit_pct', ''),
  -- The costly bonuses stay off until payout.limit_pct is set
  ('level.enabled', 'false'),
  ('level.percents', '100,50,25,50,25,25,25,25,50'),
  ('pool.enabled', 'false'),
  ('pool.percent', '150'),
  ('pool.cap_multiple', '25'),
  ('royalty.enabled', 'false'),
  ('royalty.star_directs', '10'),
  ('royalty.star_percent', '25'),
  ('royalty.crown_directs', '20'),
  ('royalty.crown_percent', '50');

-- Only where nobody has chosen another value
UPDATE plan_settings SET value = '100' WHERE key = 'withdrawal.min' AND value = '500';

-- ==================== Flyway's own record ====================
-- Tells the application that these migrations have run. Without it the application would not start.
CREATE TABLE flyway_schema_history (
  installed_rank INT NOT NULL,
  version VARCHAR(50),
  description VARCHAR(200) NOT NULL,
  type VARCHAR(20) NOT NULL,
  script VARCHAR(1000) NOT NULL,
  checksum INTEGER,
  installed_by VARCHAR(100) NOT NULL,
  installed_on TIMESTAMP NOT NULL DEFAULT now(),
  execution_time INTEGER NOT NULL,
  success BOOLEAN NOT NULL,
  CONSTRAINT flyway_schema_history_pk PRIMARY KEY (installed_rank)
);
CREATE INDEX flyway_schema_history_s_idx ON flyway_schema_history (success);
INSERT INTO flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, execution_time, success) VALUES
  (1, '1', 'auth and members', 'SQL', 'V1__auth_and_members.sql', -70308559, current_user, 0, TRUE),
  (2, '2', 'network and compensation', 'SQL', 'V2__network_and_compensation.sql', -1514603376, current_user, 0, TRUE),
  (3, '3', 'catalog cart orders', 'SQL', 'V3__catalog_cart_orders.sql', 146559283, current_user, 0, TRUE),
  (4, '4', 'payments and wallets', 'SQL', 'V4__payments_and_wallets.sql', 577931146, current_user, 0, TRUE),
  (5, '5', 'masters support audit', 'SQL', 'V5__masters_support_audit.sql', 1455719163, current_user, 0, TRUE),
  (6, '6', 'sequences timestamps indexes', 'SQL', 'V6__sequences_timestamps_indexes.sql', -1610420807, current_user, 0, TRUE),
  (7, '7', 'reference data', 'SQL', 'V7__reference_data.sql', -571984976, current_user, 0, TRUE),
  (8, '8', 'pending join requests', 'SQL', 'V8__pending_join_requests.sql', -23057231, current_user, 0, TRUE),
  (9, '9', 'orders and payments', 'SQL', 'V9__orders_and_payments.sql', 1956495705, current_user, 0, TRUE),
  (10, '10', 'closings', 'SQL', 'V10__closings.sql', -1852885506, current_user, 0, TRUE),
  (11, '11', 'masters and support', 'SQL', 'V11__masters_and_support.sql', 760162407, current_user, 0, TRUE),
  (12, '12', 'ranks count delivered orders', 'SQL', 'V12__ranks_count_delivered_orders.sql', 172107296, current_user, 0, TRUE),
  (13, '13', 'partly approved kyc', 'SQL', 'V13__partly_approved_kyc.sql', -94682419, current_user, 0, TRUE),
  (14, '14', 'shopping wallet and team bonuses', 'SQL', 'V14__shopping_wallet_and_team_bonuses.sql', -128870754, current_user, 0, TRUE);

COMMIT;
