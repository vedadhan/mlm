package com.ayuvexa.backend.compensation;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

/** The ways a member can earn. The IDs are the values of {@code incomes.type}. */
public record IncentiveType(String id, String name, @JsonProperty("short") String shortText, String icon) {

	public static final List<IncentiveType> ALL = List.of(
			new IncentiveType("retail-profit", "Retail Profit", "Up to 40% margin on MRP", "Tag"),
			new IncentiveType("direct-referral", "Direct Referral Bonus", "On purchases by members you sponsor", "UserPlus"),
			new IncentiveType("matching-bonus", "Weekly Matching Bonus", "Paid weekly on matched BV", "Scale"),
			new IncentiveType("rank-award", "Rank Achievement Award", "Gifts on every rank", "Award"),
			new IncentiveType("growth-bonus", "One Time Growth Bonus", "On rank promotion", "TrendingUp"),
			new IncentiveType("bonanza", "AYUVEXA Bonanza", "Seasonal offers & contests", "PartyPopper"),
			new IncentiveType("monthly-growth", "Monthly Growth Bonus", "On rank maintenance", "CalendarCheck"));

}
