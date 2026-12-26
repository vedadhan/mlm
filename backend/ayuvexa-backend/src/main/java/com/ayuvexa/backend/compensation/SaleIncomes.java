package com.ayuvexa.backend.compensation;

import java.math.BigDecimal;
import java.math.RoundingMode;

import com.ayuvexa.backend.compensation.Incomes.NewIncome;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Income that follows directly from one sale: the direct referral bonus and the retail profit. */
@Component
public class SaleIncomes {

	private final JdbcClient jdbc;
	private final Incomes incomes;
	private final PlanSettings settings;

	SaleIncomes(JdbcClient jdbc, Incomes incomes, PlanSettings settings) {
		this.jdbc = jdbc;
		this.incomes = incomes;
		this.settings = settings;
	}

	/** @param retailMargin MRP less DP on a sale to a customer, otherwise zero */
	private record Sale(long memberId, String what, long bv, BigDecimal retailMargin) {
	}

	private record Sponsorship(String buyer, long sponsorId) {
	}

	/** On delivery, because an order can be cancelled until then. */
	@Transactional(propagation = Propagation.MANDATORY)
	public void orderDelivered(String orderCode) {
		Sale sale = jdbc.sql("""
				SELECT member_id, 'order ' || code AS what, total_bv AS bv,
				       CASE order_type WHEN 'RETAIL' THEN total_mrp - total_dp ELSE 0 END AS retail_margin
				FROM orders WHERE code = :code""").param("code", orderCode).query(Sale.class).single();
		if (sale.retailMargin().signum() > 0) {
			incomes.create(NewIncome.of(sale.memberId(), "retail-profit", "Retail profit on " + sale.what(),
					sale.retailMargin(), "RETAIL:" + orderCode));
		}
		payDirectReferral(sale, orderCode);
	}

	@Transactional(propagation = Propagation.MANDATORY)
	public void idActivated(String activationCode) {
		if (settings.load().flag("direct.on_activation")) {
			payDirectReferral(jdbc.sql("""
					SELECT member_id, 'ID activation' AS what, bv, 0 AS retail_margin FROM activations WHERE code = :code""")
				.param("code", activationCode).query(Sale.class).single(), activationCode);
		}
	}

	/** To the sponsor, wherever the buyer is placed. The company and inactive sponsors earn nothing. */
	private void payDirectReferral(Sale sale, String reference) {
		var plan = settings.load();
		BigDecimal bonus = BigDecimal.valueOf(sale.bv()).multiply(plan.number("direct.percent")).movePointLeft(2)
			.setScale(0, RoundingMode.HALF_UP);
		if (!plan.flag("plan.confirmed") || bonus.signum() <= 0) {
			return;
		}
		jdbc.sql("""
				SELECT m.code AS buyer, s.id AS sponsor_id FROM members m JOIN members s ON s.id = m.sponsor_id
				WHERE m.id = :member AND s.status = 'ACTIVE'""")
			.param("member", sale.memberId())
			.query(Sponsorship.class)
			.optional()
			.ifPresent(found -> incomes.create(NewIncome.of(found.sponsorId(), "direct-referral",
					"Direct referral: %s of %s (%d BV)".formatted(sale.what(), found.buyer(), sale.bv()), bonus,
					"DIRECT:" + reference).from(sale.memberId(), sale.bv())));
	}

}
