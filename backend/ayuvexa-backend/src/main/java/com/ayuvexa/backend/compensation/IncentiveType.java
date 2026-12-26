package com.ayuvexa.backend.compensation;

import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.annotation.JsonProperty;

/** The ways a member can earn. The IDs are the values of {@code incomes.type}. */
public record IncentiveType(String id, String name, @JsonProperty("short") String shortText, String icon) {

	public static final List<IncentiveType> ALL = List.of(
			new IncentiveType("retail-profit", "Retail Profit", "Up to 40% margin on MRP", "Tag"),
			new IncentiveType("direct-referral", "Direct Referral Bonus", "On purchases by members you sponsor", "UserPlus"),
			new IncentiveType("matching-bonus", "Weekly Matching Bonus", "Paid weekly on matched BV", "Scale"),
			new IncentiveType("leadership-bonus", "Leadership Bonus", "On your directs' matching income", "Users"),
			new IncentiveType("repurchase-level", "Repurchase Level Bonus", "When your team shops with its shopping wallet", "Layers"),
			new IncentiveType("buyback-bonus", "Repurchase Buyback Bonus", "On repurchases of your team", "RefreshCw"),
			new IncentiveType("level-bonus", "Level Bonus", "On activations in your team", "Network"),
			new IncentiveType("pool-bonus", "Global Activation Bonus", "Shared by everyone with your package", "Globe"),
			new IncentiveType("royalty-bonus", "Leadership Royalty", "For sponsors of many active members", "Crown"),
			new IncentiveType("rank-award", "Rank Achievement Award", "Gifts on every rank", "Award"),
			new IncentiveType("growth-bonus", "One Time Growth Bonus", "On rank promotion", "TrendingUp"),
			new IncentiveType("bonanza", "AYUVEXA Bonanza", "Seasonal offers & contests", "PartyPopper"),
			new IncentiveType("monthly-growth", "Monthly Growth Bonus", "On rank maintenance", "CalendarCheck"));

	/** Bonuses that can be switched off, with the setting that does it. */
	private static final Map<String, String> SWITCHES = Map.of("level-bonus", "level.enabled", "pool-bonus", "pool.enabled",
			"royalty-bonus", "royalty.enabled");

	/** A share of these goes to the shopping wallet. The incomes of the original plan are paid in full. */
	private static final Set<String> SHARED_WITH_SHOPPING = Set.of("leadership-bonus", "repurchase-level", "buyback-bonus",
			"level-bonus", "pool-bonus", "royalty-bonus");

	/** The types that can be earned at present. */
	public static List<IncentiveType> active(PlanSettings.Values plan) {
		return ALL.stream().filter(type -> !SWITCHES.containsKey(type.id()) || plan.flag(SWITCHES.get(type.id()))).toList();
	}

	public static boolean sharedWithShopping(String type) {
		return SHARED_WITH_SHOPPING.contains(type);
	}

}
