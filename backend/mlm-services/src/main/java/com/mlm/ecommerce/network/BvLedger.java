package com.mlm.ecommerce.network;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;

import com.mlm.ecommerce.common.BusinessTime;
import com.mlm.ecommerce.compensation.Promotions;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Posts business volume to the buyer and everyone above. {@code bv_entries} is the source of truth; the
 * totals on members and in {@code member_period_bv} can always be rebuilt from it. New volume can also earn a rank.
 */
@Component
public class BvLedger {

	public enum Source {

		ORDER, ACTIVATION, REVERSAL, ADJUSTMENT

	}

	/**
	 * @param reference the order or activation code; each source can be posted only once per reference
	 * @param bv negative for a reversal
	 * @param selfDp purchase value that counts towards the buyer's own rank condition; zero for activations
	 */
	public record Posting(long memberId, Source source, String reference, long bv, BigDecimal pv, BigDecimal selfDp) {
	}

	private final JdbcClient jdbc;
	private final BinaryTree tree;
	private final Promotions promotions;
	private final Clock clock;

	BvLedger(JdbcClient jdbc, BinaryTree tree, Promotions promotions, Clock clock) {
		this.jdbc = jdbc;
		this.tree = tree;
		this.promotions = promotions;
		this.clock = clock;
	}

	/** Must run in the transaction that confirms the order or activation, so both happen or neither does. */
	@Transactional(propagation = Propagation.MANDATORY)
	public void post(Posting posting) {
		tree.lock();
		jdbc.sql("""
				INSERT INTO bv_entries (member_id, source_type, source_ref, bv, pv, dp_amount, posted_at)
				VALUES (:member, :source, :ref, :bv, :pv, :dp, :now)""")
			.param("member", posting.memberId())
			.param("source", posting.source().name())
			.param("ref", posting.reference())
			.param("bv", posting.bv())
			.param("pv", posting.pv())
			.param("dp", posting.selfDp())
			.param("now", Timestamp.from(clock.instant()))
			.update();
		jdbc.sql("UPDATE members SET self_bv = self_bv + :bv, self_dp = self_dp + :dp WHERE id = :member")
			.param("bv", posting.bv())
			.param("dp", posting.selfDp())
			.param("member", posting.memberId())
			.update();
		jdbc.sql(BinaryTree.ANCESTORS + """
				UPDATE members m
				   SET left_bv  = m.left_bv  + CASE WHEN up.leg = 'LEFT'  THEN :bv ELSE 0 END,
				       right_bv = m.right_bv + CASE WHEN up.leg = 'RIGHT' THEN :bv ELSE 0 END
				  FROM up WHERE m.id = up.id
				""").param("member", posting.memberId()).param("bv", posting.bv()).update();
		LocalDate today = BusinessTime.today(clock);
		jdbc.sql(BinaryTree.ANCESTORS + """
				INSERT INTO member_period_bv (member_id, period_type, period_start, left_bv, right_bv)
				SELECT up.id, period.type, period.start,
				       CASE WHEN up.leg = 'LEFT'  THEN :bv ELSE 0 END,
				       CASE WHEN up.leg = 'RIGHT' THEN :bv ELSE 0 END
				FROM up CROSS JOIN (VALUES ('DAY', :day::date), ('WEEK', :week::date), ('MONTH', :month::date))
				  AS period(type, start)
				ON CONFLICT (member_id, period_type, period_start) DO UPDATE
				   SET left_bv  = member_period_bv.left_bv  + EXCLUDED.left_bv,
				       right_bv = member_period_bv.right_bv + EXCLUDED.right_bv
				""")
			.param("member", posting.memberId())
			.param("bv", posting.bv())
			.param("day", today)
			.param("week", BusinessTime.weekStart(today))
			.param("month", BusinessTime.monthStart(today))
			.update();
		if (posting.bv() > 0 || posting.selfDp().signum() > 0) {
			promotions.check(posting.memberId());
		}
	}

}
