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
