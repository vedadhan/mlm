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
