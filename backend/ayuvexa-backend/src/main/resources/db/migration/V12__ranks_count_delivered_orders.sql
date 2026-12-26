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
