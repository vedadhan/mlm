package com.mlm.ecommerce.admin;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.mlm.ecommerce.auth.PublicEndpoint;
import com.mlm.ecommerce.compensation.PlanSettings;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Public plan values, so that a change made by an administrator reaches the website. */
@RestController
class ConfigController {

	private static final List<IncentiveType> INCENTIVE_TYPES = List.of(
			new IncentiveType("retail-profit", "Retail Profit", "Up to 40% margin on MRP", "Tag"),
			new IncentiveType("direct-referral", "Direct Referral Bonus", "On purchases by members you sponsor", "UserPlus"),
			new IncentiveType("matching-bonus", "Weekly Matching Bonus", "Paid weekly on matched BV", "Scale"),
			new IncentiveType("rank-award", "Rank Achievement Award", "Gifts on every rank", "Award"),
			new IncentiveType("growth-bonus", "One Time Growth Bonus", "On rank promotion", "TrendingUp"),
			new IncentiveType("bonanza", "AYUVEXA Bonanza", "Seasonal offers & contests", "PartyPopper"),
			new IncentiveType("monthly-growth", "Monthly Growth Bonus", "On rank maintenance", "CalendarCheck"));

	private static final List<KycDocument> KYC_DOCUMENTS = List.of(
			new KycDocument("aadhaar", "Aadhaar Card", "Address proof"),
			new KycDocument("pan", "PAN Card", "Age proof"),
			new KycDocument("bank", "Bank Passbook", "For incentive payout"));

	private final JdbcClient jdbc;
	private final PlanSettings settings;

	ConfigController(JdbcClient jdbc, PlanSettings settings) {
		this.jdbc = jdbc;
		this.settings = settings;
	}

	record Category(String id, String name, String icon, String tone) {
	}

	record IncentiveType(String id, String name, @JsonProperty("short") String shortText, String icon) {
	}

	@JsonInclude(JsonInclude.Include.NON_NULL)
	record Rank(int level, String name, BigDecimal qualifyDp, long selfBv, long promoBv, BigDecimal growthBonus,
			long maintBv, BigDecimal maintBonus, String gift, String giftIcon) {
	}

	record ActivationPackage(String id, String name, BigDecimal amount, long bv) {
	}

	record KycDocument(String id, String name, String purpose) {
	}

	record Config(List<Category> categories, List<IncentiveType> incentiveTypes, List<Rank> ranks,
			List<ActivationPackage> activationPackages, List<KycDocument> kycDocuments, BigDecimal matchingIncomePerBv,
			String matchingFrequency, BigDecimal matchingWeeklyCap, BigDecimal directReferralPercent,
			BigDecimal minWithdrawal, BigDecimal adminChargeRate, BigDecimal tdsRate) {
	}

	@PublicEndpoint
	@GetMapping("/config")
	Config config() {
		var plan = settings.load();
		return new Config(
				jdbc.sql("SELECT code AS id, name, icon, tone FROM categories WHERE active ORDER BY sort_order, code")
					.query(Category.class).list(),
				INCENTIVE_TYPES,
				jdbc.sql("""
						SELECT level, name, qualify_dp, self_bv, promo_bv, growth_bonus, maint_bv, maint_bonus, gift, gift_icon
						FROM ranks ORDER BY level""").query(Rank.class).list(),
				jdbc.sql("SELECT code AS id, name, amount, bv FROM activation_packages WHERE active ORDER BY amount, code")
					.query(ActivationPackage.class).list(),
				KYC_DOCUMENTS, plan.number("matching.percent").movePointLeft(2),
				plan.text("matching.frequency").toLowerCase(Locale.ROOT), plan.limit("matching.weekly_cap"),
				plan.number("direct.percent"), plan.number("withdrawal.min"), plan.number("income.admin_rate"),
				plan.number("income.tds_rate"));
	}

}
