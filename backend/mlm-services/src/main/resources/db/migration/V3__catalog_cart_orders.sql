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
