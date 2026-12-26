package com.ayuvexa.backend.compensation;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

import com.ayuvexa.backend.compensation.Incomes.NewIncome;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Income that follows directly from one sale: the retail profit, and the bonuses for the sponsors above the
 * buyer. "Level" always means the sponsor line, wherever the members are placed in the tree. An inactive
 * sponsor is counted as a level but earns nothing.
 */
@Component
public class SaleIncomes {

	/** Uplines 2 to 5 share the second part of the buyback bonus. */
	private static final int BUYBACK_LEVELS = 5;

	private final JdbcClient jdbc;
	private final Incomes incomes;
	private final PlanSettings settings;

	SaleIncomes(JdbcClient jdbc, Incomes incomes, PlanSettings settings) {
		this.jdbc = jdbc;
		this.incomes = incomes;
		this.settings = settings;
	}

	/**
	 * @param value what the sale is worth to the company: DP, or the price of the package
	 * @param retailMargin MRP less DP on a sale to a customer, otherwise zero
	 * @param redeemed paid from the shopping wallet
	 * @param repurchase an own purchase by a member whose ID was already active
	 * @param directBonus a fixed amount for the sponsor instead of a percentage; zero if there is none
	 */
	private record Sale(long memberId, String buyer, String what, long bv, BigDecimal pv, BigDecimal value,
			BigDecimal retailMargin, BigDecimal redeemed, boolean repurchase, BigDecimal directBonus) {
	}

	private record Upline(long id, int level, boolean active) {
	}

	/** On delivery, because an order can be cancelled until then. */
	@Transactional(propagation = Propagation.MANDATORY)
	public void orderDelivered(String orderCode) {
		Sale sale = jdbc.sql("""
				SELECT o.member_id, m.code AS buyer, 'order ' || o.code AS what, o.total_bv AS bv, o.total_pv AS pv, o.total_dp AS value,
				       CASE o.order_type WHEN 'RETAIL' THEN o.total_mrp - o.total_dp ELSE 0 END AS retail_margin,
				       o.shopping_amount AS redeemed, (o.order_type = 'REPURCHASE' AND NOT o.activated_member) AS repurchase,
				       0 AS direct_bonus
				FROM orders o JOIN members m ON m.id = o.member_id WHERE o.code = :code""")
			.param("code", orderCode).query(Sale.class).single();
		if (sale.retailMargin().signum() > 0) {
			incomes.create(NewIncome.of(sale.memberId(), "retail-profit", "Retail profit on " + sale.what(),
					sale.retailMargin(), "RETAIL:" + orderCode));
		}
		var plan = settings.load();
		List<NewIncome> bonuses = new ArrayList<>(direct(plan, sale, orderCode));
		if (sale.repurchase()) {
			bonuses.addAll(repurchase(plan, sale, orderCode));
		}
		pay(plan, sale, bonuses);
	}

	@Transactional(propagation = Propagation.MANDATORY)
	public void idActivated(String activationCode) {
		Sale sale = jdbc.sql("""
				SELECT a.member_id, m.code AS buyer, 'ID activation' AS what, a.bv, e.pv, a.amount AS value, 0 AS retail_margin,
				       0 AS redeemed, FALSE AS repurchase, p.direct_bonus
				FROM activations a JOIN members m ON m.id = a.member_id JOIN activation_packages p ON p.code = a.package_code
				JOIN bv_entries e ON e.source_type = 'ACTIVATION' AND e.source_ref = a.code WHERE a.code = :code""")
			.param("code", activationCode).query(Sale.class).single();
		var plan = settings.load();
		List<NewIncome> bonuses = new ArrayList<>();
		if (plan.flag("direct.on_activation")) {
			bonuses.addAll(direct(plan, sale, activationCode));
		}
		if (plan.flag("level.enabled")) {
			bonuses.addAll(levels(plan, sale, activationCode));
		}
		pay(plan, sale, bonuses);
	}

	/** Nothing is paid before the plan is confirmed, and never more than the payout limit allows for this sale. */
	private void pay(PlanSettings.Values plan, Sale sale, List<NewIncome> bonuses) {
		if (!plan.flag("plan.confirmed")) {
			return;
		}
		BigDecimal total = bonuses.stream().map(NewIncome::gross).reduce(BigDecimal.ZERO, BigDecimal::add);
		BigDecimal limit = PayoutLimit.allowed(plan, sale.value());
		boolean tooMuch = limit != null && total.compareTo(limit) > 0;
		incomes.create(bonuses.stream()
			.map(bonus -> tooMuch ? bonus.withGross(PayoutLimit.reduce(bonus.gross(), limit, total)) : bonus)
			.filter(bonus -> bonus.gross().signum() > 0)
			.toList());
	}

	/** The company earns nothing as a sponsor. */
	private List<NewIncome> direct(PlanSettings.Values plan, Sale sale, String reference) {
		BigDecimal bonus = sale.directBonus().signum() > 0 ? sale.directBonus()
				: BigDecimal.valueOf(sale.bv()).multiply(plan.number("direct.percent")).movePointLeft(2)
					.setScale(0, RoundingMode.HALF_UP);
		return uplines(sale, 1).stream().filter(Upline::active)
			.map(sponsor -> NewIncome.of(sponsor.id(), "direct-referral",
					"Direct referral: %s of %s (%d BV)".formatted(sale.what(), sale.buyer(), sale.bv()), bonus,
					"DIRECT:" + reference).from(sale.memberId(), sale.bv()))
			.toList();
	}

	/** Levels 2 and up of a package. Level 1 is the direct referral bonus. */
	private List<NewIncome> levels(PlanSettings.Values plan, Sale sale, String reference) {
		List<BigDecimal> percents = plan.numbers("level.percents");
		return uplines(sale, percents.size() + 1).stream()
			.filter(upline -> upline.active() && upline.level() >= 2)
			.map(upline -> bonus(upline, sale, "level-bonus", "Level bonus",
					sale.pv().multiply(percents.get(upline.level() - 2)).movePointLeft(2), "LEVEL:" + reference))
			.toList();
	}

	/** Two bonuses: one on what the buyer redeemed from the shopping wallet, one on the BV. 1 BV is worth ₹1. */
	private List<NewIncome> repurchase(PlanSettings.Values plan, Sale sale, String reference) {
		int depth = plan.number("repurchase.levels").intValueExact();
		BigDecimal perLevel = sale.redeemed().multiply(plan.number("repurchase.level_pct")).movePointLeft(2)
			.divide(BigDecimal.valueOf(depth), 2, RoundingMode.DOWN);
		BigDecimal bv = BigDecimal.valueOf(sale.bv());
		BigDecimal first = bv.multiply(plan.number("buyback.first_pct")).movePointLeft(2);
		BigDecimal next = bv.multiply(plan.number("buyback.next_pct")).movePointLeft(2)
			.divide(BigDecimal.valueOf(BUYBACK_LEVELS - 1), 2, RoundingMode.DOWN);
		List<NewIncome> bonuses = new ArrayList<>();
		for (Upline upline : uplines(sale, Math.max(depth, BUYBACK_LEVELS))) {
			if (!upline.active()) {
				continue;
			}
			if (upline.level() <= depth) {
				bonuses.add(bonus(upline, sale, "repurchase-level", "Repurchase level bonus", perLevel, "REPURCHASE:" + reference));
			}
			if (upline.level() <= BUYBACK_LEVELS) {
				bonuses.add(bonus(upline, sale, "buyback-bonus", "Repurchase buyback", upline.level() == 1 ? first : next,
						"BUYBACK:" + reference));
			}
		}
		return bonuses;
	}

	/** Whole rupees, rounded down so that the shares never add up to more than their total. */
	private static NewIncome bonus(Upline upline, Sale sale, String type, String name, BigDecimal amount, String key) {
		return NewIncome.of(upline.id(), type,
				"%s: %s of %s, level %d".formatted(name, sale.what(), sale.buyer(), upline.level()),
				amount.setScale(0, RoundingMode.DOWN), key + ":" + upline.level()).from(sale.memberId(), sale.bv());
	}

	private List<Upline> uplines(Sale sale, int depth) {
		return jdbc.sql("""
				WITH RECURSIVE up AS (
				  SELECT sponsor_id AS id, 1 AS level FROM members WHERE id = :member AND sponsor_id IS NOT NULL
				  UNION ALL
				  SELECT m.sponsor_id, up.level + 1 FROM up JOIN members m ON m.id = up.id
				  WHERE m.sponsor_id IS NOT NULL AND up.level < :depth
				)
				SELECT up.id, up.level, m.status = 'ACTIVE' AS active FROM up JOIN members m ON m.id = up.id ORDER BY up.level""")
			.param("member", sale.memberId()).param("depth", depth).query(Upline.class).list();
	}

}
