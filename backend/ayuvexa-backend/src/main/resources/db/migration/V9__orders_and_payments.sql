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
