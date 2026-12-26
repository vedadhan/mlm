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

	record ActivationPackage(String id, String name, BigDecimal amount, long bv) {
	}

	record KycDocument(String id, String name, String purpose) {
	}

	record Config(List<Category> categories, List<IncentiveType> incentiveTypes, List<Ranks.Rank> ranks,
			List<ActivationPackage> activationPackages, List<KycDocument> kycDocuments, BigDecimal matchingIncomePerBv,
			String matchingFrequency, BigDecimal matchingWeeklyCap, BigDecimal directReferralPercent,
			BigDecimal minWithdrawal, BigDecimal adminChargeRate, BigDecimal tdsRate) {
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
				IncentiveType.ALL,
				ranks.all(),
				jdbc.sql("SELECT code AS id, name, amount, bv FROM activation_packages WHERE active ORDER BY amount, code")
					.query(ActivationPackage.class).list(),
				KYC_DOCUMENTS, plan.number("matching.percent").movePointLeft(2),
				plan.text("matching.frequency").toLowerCase(Locale.ROOT), plan.limit("matching.weekly_cap"),
				plan.number("direct.percent"), plan.number("withdrawal.min"), plan.number("income.admin_rate"),
				plan.number("income.tds_rate"));
	}

}
