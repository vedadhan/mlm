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
