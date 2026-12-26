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
