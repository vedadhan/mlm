package com.ayuvexa.backend.admin;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;

import com.ayuvexa.backend.auth.PublicEndpoint;
import com.ayuvexa.backend.compensation.IncentiveType;
import com.ayuvexa.backend.compensation.PlanSettings;
import com.ayuvexa.backend.compensation.Ranks;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Public plan values, so that a change made by an administrator reaches the website. */
@RestController
class ConfigController {

	private static final List<KycDocument> KYC_DOCUMENTS = List.of(
			new KycDocument("aadhaar", "Aadhaar Card", "Address proof"),
			new KycDocument("pan", "PAN Card", "Age proof"),
			new KycDocument("bank", "Bank Passbook", "For incentive payout"));

	private final JdbcClient jdbc;
	private final PlanSettings settings;
	private final Ranks ranks;
	private final Masters masters;

	ConfigController(JdbcClient jdbc, PlanSettings settings, Ranks ranks, Masters masters) {
		this.jdbc = jdbc;
		this.settings = settings;
		this.ranks = ranks;
		this.masters = masters;
	}

	record Category(String id, String name, String icon, String tone) {
	}

	/** @param contents what the kit contains, for example "2 × Herbal Soap"; empty if not set */
	record ActivationPackage(String id, String name, BigDecimal amount, long bv, BigDecimal pv, BigDecimal weeklyCap,
			List<String> contents) {
	}

	record KycDocument(String id, String name, String purpose) {
	}

	record Config(List<Category> categories, List<IncentiveType> incentiveTypes, List<Ranks.Rank> ranks,
			List<ActivationPackage> activationPackages, List<KycDocument> kycDocuments, BigDecimal matchingIncomePerBv,
			String matchingFrequency, BigDecimal matchingWeeklyCap, BigDecimal directReferralPercent,
			BigDecimal minWithdrawal, BigDecimal adminChargeRate, BigDecimal tdsRate, BigDecimal shoppingMaxOrderPercent,
			BigDecimal shoppingIncomeSharePercent) {
	}

	@PublicEndpoint
	@GetMapping("/masters/locations")
	Masters.Locations locations() {
		return masters.locations();
	}

	@PublicEndpoint
	@GetMapping("/config")
	Config config() {
		var plan = settings.load();
		return new Config(
				jdbc.sql("SELECT code AS id, name, icon, tone FROM categories WHERE active ORDER BY sort_order, code")
					.query(Category.class).list(),
				IncentiveType.active(plan),
				ranks.all(),
				packages(plan.limit("matching.weekly_cap")),
				KYC_DOCUMENTS, plan.number("matching.percent").movePointLeft(2),
				plan.text("matching.frequency").toLowerCase(Locale.ROOT), plan.limit("matching.weekly_cap"),
				plan.number("direct.percent"), plan.number("withdrawal.min"), plan.number("income.admin_rate"),
				plan.number("income.tds_rate"), plan.number("shopping.max_order_pct"),
				plan.number("shopping.income_share_pct"));
	}

	/** @param generalCap for packages without a cap of their own; null for no limit */
	private List<ActivationPackage> packages(BigDecimal generalCap) {
		return jdbc.sql("""
				SELECT p.code, p.name, p.amount, p.bv, p.pv, p.weekly_cap,
				       ARRAY(SELECT i.qty || ' × ' || r.name FROM package_items i JOIN products r ON r.id = i.product_id
				             WHERE i.package_code = p.code ORDER BY r.name, r.id) AS contents
				FROM activation_packages p WHERE p.active ORDER BY p.amount, p.code""")
			.query((row, n) -> new ActivationPackage(row.getString("code"), row.getString("name"), row.getBigDecimal("amount"),
					row.getLong("bv"), row.getBigDecimal("pv"),
					row.getBigDecimal("weekly_cap").signum() > 0 ? row.getBigDecimal("weekly_cap") : generalCap,
					List.of((String[]) row.getArray("contents").getArray())))
			.list();
	}

}
