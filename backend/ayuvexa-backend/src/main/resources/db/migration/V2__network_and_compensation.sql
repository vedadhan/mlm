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
