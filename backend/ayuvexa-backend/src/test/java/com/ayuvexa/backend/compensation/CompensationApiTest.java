package com.ayuvexa.backend.compensation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import com.ayuvexa.backend.Api.Reply;
import com.ayuvexa.backend.ApiTest;
import com.ayuvexa.backend.common.BusinessTime;
import com.ayuvexa.backend.network.BvLedger;
import com.ayuvexa.backend.order.ShopTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

/** Closings cover every member, so this class has a database of its own and starts each test with clean periods. */
@TestPropertySource(properties = "test.database=compensation")
@ApiTest
@Import(CompensationApiTest.TestClock.class)
class CompensationApiTest extends ShopTestBase {

	/** Runs on real time, except while a test posts BV on an earlier day. */
	static class PastClock extends Clock {

		volatile Instant fixed;

		@Override
		public Instant instant() {
			return fixed == null ? Instant.now() : fixed;
		}

		@Override
		public ZoneId getZone() {
			return ZoneOffset.UTC;
		}

		@Override
		public Clock withZone(ZoneId zone) {
			return this;
		}

	}

	@TestConfiguration
	static class TestClock {

		@Bean
		@Primary
		PastClock pastClock() {
			return new PastClock();
		}

	}

	@Autowired
	PastClock clock;

	@Autowired
	BvLedger bv;

	@Autowired
	Closings closings;

	@Autowired
	TransactionTemplate transactions;

	private LocalDate thisWeek;
	private String left;
	private String right;

	@BeforeEach
	void cleanPeriods() {
		thisWeek = BusinessTime.weekStart(BusinessTime.today(clock));
		for (String table : List.of("matching_closings", "closing_runs", "member_period_bv", "incomes", "payout_runs", "member_ranks")) {
			jdbc.sql("DELETE FROM " + table).update();
		}
		jdbc.sql("UPDATE members SET carry_forward_left_bv = 0, carry_forward_right_bv = 0, rank_level = 0").update();
		set("plan.confirmed", "true");
		set("matching.percent", "100");
		set("matching.weekly_cap", "5000");
		set("matching.daily_cap", "");
		set("matching.company_cap_pct", "");
		set("direct.percent", "5");
		set("direct.on_activation", "true");
		set("income.tds_rate_no_pan", "0.02");
		// These have their own tests: TeamBonusApiTest
		for (String key : List.of("leadership.percent", "repurchase.level_pct", "buyback.first_pct", "buyback.next_pct")) {
			set(key, "0");
		}
		frequency("WEEKLY", LocalDate.of(2000, 1, 3));
		left = member(me, "left");
		right = member(me, "right");
		activate(me);
	}

	// ---------- matching ----------

	@Test
	void weeklyMatchingFollowsTheExamplesOfTheSpecification() {
		confirmedOn(thisWeek.minusWeeks(3).plusDays(2)); // a Wednesday: its whole week counts
		LocalDate first = thisWeek.minusWeeks(3);
		post(left, 100, first);
		post(right, 700, first.plusDays(6));
		post(left, 900, first.plusWeeks(1));
		post(right, 200, first.plusWeeks(1));
		post(left, 7900, first.plusWeeks(2));
		post(right, 6500, first.plusWeeks(2));
		post(left, 5000, thisWeek); // still open
		post(right, 5000, thisWeek);

		assertThat(closings.runDueMatching()).isEqualTo(3);
		JsonNode rows = mine("/matching").body();
		assertThat(rows).hasSize(3);
		assertRow(rows.get(2), 100, 700, 100, 0, 600, 100, 0);
		assertRow(rows.get(1), 900, 800, 800, 100, 0, 800, 0);
		assertRow(rows.get(0), 8000, 6500, 6500, 1500, 0, 5000, 1500);
		assertThat(rows.get(0).get("newLeft").asInt()).isEqualTo(7900);
		assertThat(rows.get(0).get("week").asString()).startsWith("Week ");
		assertThat(rows.get(0).get("percent").asInt()).isEqualTo(100);

		JsonNode income = mine("/incomes?type=matching-bonus&status=unpaid").body();
		assertThat(income).hasSize(3);
		assertThat(rows.get(0).get("net")).isEqualTo(income.get(0).get("net"));
		assertThat(rows.get(0).has("memberId")).isFalse();
		String all = "/admin/matching?from=" + thisWeek.minusWeeks(1) + "&to=" + thisWeek;
		assertThat(api.get(all, admin).body().valueStream().map(row -> row.get("memberId").asString())).contains(me);
		assertThat(api.get(all + "&memberId=" + me, admin).body()).hasSize(1);
		assertThat(api.get("/admin/matching", token).status()).isEqualTo(403);
		assertThat(figures(income.get(2))).isEqualTo("100/2/5/93");
		assertThat(figures(income.get(0))).isEqualTo("5000/100/250/4650");
		assertThat(income.get(2).get("matchedBv").asInt()).isEqualTo(100);
		assertThat(income.get(2).has("memberName")).isFalse();
		assertThat(carry(me)).isEqualTo("1500/0");
		assertThat(carry("AYU100245")).as("only one leg above").isEqualTo("16300/0");
		assertThat(mine("/dashboard").body().at("/bv/matched").asInt()).isEqualTo(7400);

		assertThat(closings.runDueMatching()).as("a second run does nothing").isZero();
		assertThat(mine("/incomes").body()).hasSize(3);
		Reply again = run("weekly", first);
		assertThat(again.status()).isEqualTo(409);
		assertThat(again.text("message")).isEqualTo("This period has already been closed");
	}

	@Test
	void aCancelledOrderIsRecoveredFromLaterSales() {
		LocalDate first = confirmedWeeksAgo(3);
		post(left, 100, first);
		post(right, 100, first);
		post(left, -100, first.plusWeeks(1));
		post(left, 150, first.plusWeeks(2));
		post(right, 80, first.plusWeeks(2));
		closings.runDueMatching();
		JsonNode rows = mine("/matching").body();
		assertRow(rows.get(2), 100, 100, 100, 0, 0, 100, 0);
		assertRow(rows.get(1), -100, 0, 0, -100, 0, 0, 0);
		assertRow(rows.get(0), 50, 80, 50, 0, 30, 50, 0);
		assertThat(mine("/incomes").body()).hasSize(2);
	}

	@Test
	void anInactiveMemberKeepsTheBvButEarnsNothing() {
		LocalDate first = confirmedWeeksAgo(3);
		jdbc.sql("UPDATE members SET status = 'INACTIVE' WHERE code = :c").param("c", me).update();
		post(left, 300, first);
		post(right, 200, first);
		assertThat(run("weekly", first).status()).isEqualTo(200);
		assertThat(carry(me)).isEqualTo("300/200");
		assertThat(mine("/incomes").body()).isEmpty();
		activate(me);
		assertThat(run("weekly", first.plusWeeks(1)).body().get("gross").asInt()).as("no new BV is needed").isEqualTo(200);
		assertThat(carry(me)).isEqualTo("100/0");
		assertThat(run("weekly", first.plusWeeks(2)).body().get("members").asInt()).isZero();
	}

	@Test
	void dailyClosingsRespectBothCaps() {
		set("matching.daily_cap", "80");
		set("matching.weekly_cap", "200");
		LocalDate monday = confirmedWeeksAgo(2);
		frequency("DAILY", monday);
		for (int day : new int[] { 0, 1, 2, 3, 7 }) {
			post(left, 100, monday.plusDays(day));
			post(right, 100, monday.plusDays(day));
		}
		assertThat(closings.runDueMatching()).isGreaterThanOrEqualTo(14);
		assertThat(mine("/matching").body().valueStream().map(row -> row.get("amount").asInt() + "+" + row.get("cappedAmount").asInt()))
			.containsExactly("80+20", "0+100", "40+60", "80+20", "80+20");
		assertThat(mine("/matching").body().get(4).get("week").asString()).isEqualTo(IncomeReader.label(ClosingType.DAILY, monday));
		assertThat(carry(me)).as("capped BV is used up").isEqualTo("0/0");
	}

	@Test
	void theCompanyCapReducesEveryoneEqually() {
		set("matching.company_cap_pct", "10");
		LocalDate week = confirmedWeeksAgo(1);
		String leftLeft = member(left, "left");
		String leftRight = member(left, "right");
		activate(left);
		post(right, 300, "1000", week);
		post(leftLeft, 201, "1000", week); // left matches 100; me matches 300 of 301
		post(leftRight, 100, "500", week);
		// 10% of 2,500 is 250, for bonuses of 400
		JsonNode preview = preview("weekly", week).body();
		assertThat(preview.get("periodSales").asInt()).isEqualTo(2500);
		assertThat(preview.get("matchedBv").asInt()).isEqualTo(400);
		assertThat(preview.get("gross").asInt()).isEqualTo(249);
		assertThat(preview.get("cappedAmount").asInt()).isEqualTo(151);
		assertThat(preview.get("payoutPercent").asDouble()).isEqualTo(10.0);
		assertThat(preview.has("status")).isFalse();
		assertThat(mine("/matching").body()).as("a preview saves nothing").isEmpty();
		JsonNode done = run("weekly", week).body();
		assertThat(done.get("gross")).isEqualTo(preview.get("gross"));
		assertThat(mine("/matching").body().get(0).get("amount").asInt()).isEqualTo(187);
		assertThat(jdbc.sql("SELECT amount::int FROM matching_closings c JOIN members m ON m.id = c.member_id WHERE m.code = :c")
			.param("c", left).query(Integer.class).single()).isEqualTo(62);
		JsonNode listed = api.get("/admin/closings", admin).body();
		assertThat(listed).hasSize(1);
		assertThat(listed.get(0).get("status").asString()).isEqualTo("done");
		assertThat(listed.get(0).get("cappedAmount").asInt()).isEqualTo(151);
	}

	@Test
	void nothingIsPaidUntilThePlanIsConfirmed() {
		LocalDate week = confirmedWeeksAgo(2);
		set("plan.confirmed", "false");
		post(left, 100, week);
		post(right, 100, week);
		assertThat(preview("weekly", week).body().get("gross").asInt()).isEqualTo(100);
		assertThat(run("weekly", week).text("message")).startsWith("The compensation plan has not been confirmed");
		assertThat(closings.runDueMatching() + closings.runDueMonthly()).isZero();
		deliver(orderBy(left));
		assertThat(mine("/incomes").body()).isEmpty();

		set("plan.confirmed", "true"); // today
		assertThat(run("weekly", week).text("message")).startsWith("Closings start from ");
		assertThat(closings.runDueMatching()).as("this week has not ended").isZero();
	}

	@Test
	void periodsAreClosedInOrder() {
		LocalDate first = confirmedWeeksAgo(2);
		assertThat(run("weekly", first.plusWeeks(1)).text("message")).isEqualTo("Run the weekly closing of " + first + " first");
		assertThat(run("daily", first).text("message")).isEqualTo("Run the weekly closing of " + first + " first");
		assertThat(run("weekly", first.plusDays(1)).text("message")).isEqualTo("A weekly period starts on a Monday");
		assertThat(run("weekly", thisWeek).text("message")).isEqualTo("This period has not ended yet");
		assertThat(run("monthly", LocalDate.of(2020, 1, 1)).text("message")).isEqualTo("Run the weekly closing of " + first + " first");
		assertThat(run("yearly", first).status()).isEqualTo(422);
		assertThat(run("weekly", null).status()).isEqualTo(422);
		assertThat(preview("weekly", thisWeek.plusWeeks(1)).status()).isEqualTo(422);
		assertThat(preview("weekly", thisWeek).status()).isEqualTo(200);
		assertThat(run("weekly", first).status()).isEqualTo(200);
		assertThat(preview("daily", first.plusDays(3)).status()).as("inside a closed week").isEqualTo(409);
		assertThat(api.post("/admin/closings/run", "{\"type\":\"weekly\",\"periodStart\":\"soon\"}", admin).status()).isEqualTo(400);
		assertThat(api.get("/admin/closings", token).status()).isEqualTo(403);
	}

	@Test
	void aChangedFrequencyStartsOnAMonday() {
		LocalDate first = confirmedWeeksAgo(2);
		frequency("DAILY", first.plusWeeks(1));
		for (int day : new int[] { 0, 7, 8 }) {
			post(left, 100, first.plusDays(day));
			post(right, 100, first.plusDays(day));
		}
		closings.runDueMatching();
		assertThat(jdbc.sql("SELECT run_type FROM closing_runs ORDER BY period_start LIMIT 3").query(String.class).list())
			.containsExactly("WEEKLY", "DAILY", "DAILY");
		assertThat(jdbc.sql("SELECT SUM(amount)::int FROM matching_closings").query(Integer.class).single()).isEqualTo(300);

		jdbc.sql("UPDATE plan_settings SET value = 'DAILY' WHERE key = 'matching.frequency'").update();
		assertThat(jdbc.sql("SELECT max(starts_on) FROM setting_history WHERE key = 'matching.frequency'").query(LocalDate.class).single())
			.isEqualTo(thisWeek.plusWeeks(1));
	}

	@Test
	void aFailedClosingChangesNothingAndCanBeRepeated() {
		LocalDate week = confirmedWeeksAgo(1);
		post(left, 100, week);
		post(right, 100, week);
		jdbc.sql("ALTER TABLE incomes ADD CONSTRAINT broken CHECK (type <> 'matching-bonus')").update();
		try {
			assertThatThrownBy(closings::runDueMatching).isInstanceOf(RuntimeException.class);
		}
		finally {
			jdbc.sql("ALTER TABLE incomes DROP CONSTRAINT broken").update();
		}
		assertThat(api.get("/admin/closings", admin).body().get(0).get("status").asString()).isEqualTo("failed");
		assertThat(mine("/matching").body()).isEmpty();
		assertThat(carry(me)).isEqualTo("0/0");
		assertThat(closings.runDueMonthly()).as("months wait for matching").isZero();
		assertThat(run("weekly", week).body().get("gross").asInt()).isEqualTo(100);
		assertThat(api.get("/admin/closings", admin).body().get(0).get("status").asString()).isEqualTo("done");
	}

	@Test
	void twoRunsAtTheSameMomentPayOnce() {
		LocalDate week = confirmedWeeksAgo(1);
		post(left, 100, week);
		post(right, 100, week);
		assertThat(IntStream.range(0, 6).parallel().map(i -> run("weekly", week).status()).boxed().toList())
			.containsOnlyOnce(200).contains(409);
		assertThat(mine("/incomes").body()).hasSize(1);
	}

	@Test
	void twentyThousandMembersAreClosedQuickly() {
		LocalDate week = confirmedWeeksAgo(1);
		jdbc.sql("""
				INSERT INTO members (code, name, email, mobile, position, status, joined_at, left_bv, right_bv)
				SELECT 'BULK' || n, 'Bulk', 'bulk' || n || '@x.in', '5' || lpad(n::text, 9, '0'), 'LEFT', 'ACTIVE', now(), 0, 0
				FROM generate_series(1, 20000) AS n""").update();
		jdbc.sql("""
				INSERT INTO member_period_bv (member_id, period_type, period_start, left_bv, right_bv)
				SELECT id, 'WEEK', :week, 100, 150 FROM members WHERE code LIKE 'BULK%'""").param("week", week).update();
		long start = System.nanoTime();
		JsonNode done = run("weekly", week).body();
		long millis = (System.nanoTime() - start) / 1_000_000;
		System.out.println("Closing 20000 members: " + millis + " ms");
		assertThat(done.get("gross").asInt()).isEqualTo(2_000_000);
		assertThat(millis).isLessThan(60_000);
		for (String table : List.of("matching_closings", "incomes", "member_period_bv")) {
			jdbc.sql("DELETE FROM " + table).update();
		}
		jdbc.sql("DELETE FROM members WHERE code LIKE 'BULK%'").update();
	}

	// ---------- sales ----------

	@Test
	void theSponsorEarnsOnDelivery() {
		String below = member(me, "left"); // sponsored by me, placed under left
		String order = orderBy(below);
		assertThat(mine("/incomes").body()).as("an order can still be cancelled").isEmpty();
		deliver(order);
		JsonNode income = mine("/incomes?type=direct-referral").body();
		assertThat(income).hasSize(1);
		// 4 x 50 BV at 5%
		assertThat(figures(income.get(0))).isEqualTo("10/0/1/9");
		assertThat(income.get(0).get("fromMemberId").asString()).isEqualTo(below);
		assertThat(income.get(0).get("baseBv").asInt()).isEqualTo(200);
		assertThat(jdbc.sql("SELECT count(*) FROM incomes").query(Integer.class).single()).as("one level only").isEqualTo(1);

		deliver(orderBy(below));
		assertThat(mine("/incomes").body()).as("every purchase counts").hasSize(2);
		jdbc.sql("UPDATE members SET status = 'INACTIVE' WHERE code = :c").param("c", me).update();
		deliver(orderBy(below));
		assertThat(mine("/incomes").body()).as("the sponsor must be active").hasSize(2);
	}

	@Test
	void anActivationPaysTheSponsorToo() {
		activatePackage(left);
		JsonNode income = mine("/incomes").body();
		assertThat(income).hasSize(1);
		assertThat(figures(income.get(0))).isEqualTo("25/1/1/23");
		set("direct.on_activation", "false");
		activatePackage(right);
		assertThat(mine("/incomes").body()).hasSize(1);
	}

	@Test
	void retailProfitIsTheMargin() {
		String id = product(9);
		fund("1000");
		String order = buy(id, 2, "WALLET").text("id");
		String other = buy(id, 2, "WALLET").text("id");
		jdbc.sql("UPDATE orders SET order_type = 'RETAIL' WHERE code = :c").param("c", order).update();
		deliver(order);
		deliver(other);
		JsonNode income = mine("/incomes").body();
		assertThat(income).hasSize(1);
		assertThat(income.get(0).get("type").asString()).isEqualTo("retail-profit");
		assertThat(figures(income.get(0))).isEqualTo("90/2/5/83"); // 4.5 rounds up
	}

	@Test
	void aMemberWithoutPanCanHaveAHigherTax() {
		set("income.tds_rate_no_pan", "0.2");
		bonanza(me, "1000");
		assertThat(figures(mine("/incomes").body().get(0))).isEqualTo("1000/200/50/750");
		assertThat(api.send("PATCH", "/admin/members/" + me, "{\"pan\":\"ABCPM1234K\"}", admin).status()).isEqualTo(200);
		bonanza(me, "1000");
		assertThat(figures(mine("/incomes").body().get(0))).isEqualTo("1000/20/50/930");
	}

	// ---------- ranks ----------

	@Test
	void ranksAreAwardedInOrderAndKept() {
		post(left, 50_000, LocalDate.now(BusinessTime.ZONE));
		post(right, 49_999, LocalDate.now(BusinessTime.ZONE));
		assertThat(rank(me)).as("own purchases are missing").isZero();
		post(me, 1500, "2499", LocalDate.now(BusinessTime.ZONE));
		assertThat(rank(me)).as("one rupee short").isZero();
		post(me, 0, "7501", LocalDate.now(BusinessTime.ZONE));
		assertThat(rank(me)).as("two at once").isEqualTo(2);
		post(right, 1, LocalDate.now(BusinessTime.ZONE));
		assertThat(rank(me)).as("an ancestor is promoted by a sale below").isEqualTo(3);
		post(right, -50_000, LocalDate.now(BusinessTime.ZONE));
		post(left, 1, LocalDate.now(BusinessTime.ZONE));
		assertThat(rank(me)).as("never lost").isEqualTo(3);

		JsonNode growth = mine("/incomes?type=growth-bonus").body();
		assertThat(growth.valueStream().map(row -> row.get("gross").asInt())).containsExactlyInAnyOrder(1000, 2500, 5000);
		JsonNode awards = mine("/incomes?type=rank-award").body();
		assertThat(awards).hasSize(3);
		assertThat(awards.get(0).get("gift").asString()).isEqualTo("Company Bag");
		assertThat(figures(awards.get(0))).isEqualTo("0/0/0/0");

		JsonNode mine = mine("/rewards").body();
		assertThat(mine).hasSize(15);
		assertThat(mine.get(0).get("status").asString()).isEqualTo("achieved");
		assertThat(mine.get(3).get("status").asString()).isEqualTo("pending");
		assertThat(mine.get(3).get("achievedAt").isNull()).isTrue();
		List<JsonNode> rewards = api.get("/admin/rewards", admin).body().valueStream()
			.filter(row -> row.get("memberId").asString().equals(me)).toList();
		assertThat(rewards).hasSize(3);
		String id = rewards.get(2).get("id").asString();
		Reply delivered = api.post("/admin/rewards/" + id + "/deliver", "{\"remark\":\" Handed over \"}", admin);
		assertThat(delivered.text("status")).isEqualTo("delivered");
		assertThat(delivered.text("remark")).isEqualTo("Handed over");
		Reply again = api.post("/admin/rewards/" + id + "/deliver", "{}", admin);
		assertThat(again.status()).isEqualTo(409);
		assertThat(again.text("message")).isEqualTo("This reward is already delivered");
		assertThat(api.post("/admin/rewards/RWD1/deliver", "{}", admin).status()).isEqualTo(404);
		assertThat(mine("/rewards").body().valueStream().filter(row -> row.get("status").asString().equals("delivered"))).hasSize(1);
	}

	/** Otherwise a member could order, collect the rank bonus, and cancel for a full refund. */
	@Test
	void anOrderCountsForRanksOnlyWhenDelivered() {
		LocalDate today = BusinessTime.today(clock);
		post(left, 7000, today);
		post(right, 6900, today);
		post(me, 500, "2500", today);
		String cancelled = orderBy(right);
		assertThat(rank(me)).as("7100 on the right, 200 of it not delivered").isZero();
		JsonNode progress = mine("/rank-progress").body();
		assertThat(progress.get("rightBv").asInt()).isEqualTo(6900);
		assertThat(progress.get("monthRightBv").asInt()).isEqualTo(6900);
		assertThat(mine("/rewards").body().get(0).get("rightBv").asInt()).isEqualTo(6900);
		assertThat(mine("").body().get("rightBv").asInt()).as("matching counts it already").isEqualTo(7100);
		setOrder(cancelled, "cancelled");
		assertThat(mine("/rank-progress").body().get("rightBv").asInt()).as("nothing to take back").isEqualTo(6900);
		assertThat(rank(me)).isZero();
		assertThat(mine("/incomes").body()).isEmpty();

		String kept = orderBy(right);
		setOrder(kept, "shipped");
		assertThat(rank(me)).as("a shipped order can still be cancelled").isZero();
		deliver(kept);
		assertThat(rank(me)).isEqualTo(1);
		assertThat(mine("/rank-progress").body().get("monthRightBv").asInt()).isEqualTo(7100);
		assertThat(mine("/incomes?type=growth-bonus").body()).hasSize(1);
	}

	@Test
	void ownPurchasesCountForRanksOnlyWhenDelivered() {
		LocalDate today = BusinessTime.today(clock);
		post(left, 7000, today);
		post(right, 7000, today);
		post(me, 300, "2080", today);
		String order = orderBy(me); // 200 BV and 420 DP
		assertThat(rank(me)).isZero();
		deliver(order);
		assertThat(rank(me)).isEqualTo(1);
	}

	@Test
	void theMonthlyBonusGoesToThoseWhoHeldTheRankAllMonth() {
		LocalDate month = BusinessTime.monthStart(BusinessTime.today(clock)).minusMonths(1);
		confirmedOn(month);
		String newcomer = left;
		String quiet = right;
		activate(newcomer);
		activate(quiet);
		giveRank(me, 1, month.minusDays(1));
		giveRank(me, 2, month.plusDays(20)); // judged as rank 1 this month
		giveRank(newcomer, 1, month);
		giveRank(quiet, 1, month.minusDays(9));
		monthBv(me, month, 1500, 1500);
		monthBv(newcomer, month, 9000, 9000);
		monthBv(quiet, month, 9000, 1499);
		assertThat(run("monthly", month).text("message")).as("after matching").startsWith("Run the weekly closing of ");
		closings.runDueMatching();
		assertThat(preview("monthly", month).body().get("gross").asInt()).isEqualTo(1000);
		assertThat(closings.runDueMonthly()).isEqualTo(1);
		assertThat(closings.runDueMonthly()).isZero();
		JsonNode income = mine("/incomes?type=monthly-growth").body();
		assertThat(income).hasSize(1);
		assertThat(figures(income.get(0))).isEqualTo("1000/20/50/930");
		assertThat(jdbc.sql("SELECT count(*) FROM incomes WHERE type = 'monthly-growth'").query(Integer.class).single()).isEqualTo(1);
	}

	@Test
	void administratorsEditRanks() {
		giveRank(me, 1, LocalDate.of(2026, 1, 1));
		JsonNode ranks = api.get("/admin/ranks", admin).body();
		assertThat(ranks).hasSize(15);
		assertThat(ranks.get(0).get("name").asString()).isEqualTo("AYU-Spark");
		assertThat(ranks.get(0).get("achievers").get(0).get("id").asString()).isEqualTo(me);
		assertThat(ranks.get(1).get("achievers")).isEmpty();
		String body = """
				{"name":"%s","qualifyDp":null,"selfBv":2500,"promoBv":%s,"growthBonus":%s,"maintBv":25000,"maintBonus":10000,"gift":"Suit Length"}""";
		assertThat(updateRank(4, body.formatted("AYU-Spark", "90000", "10000"))).isEqualTo(422);
		assertThat(updateRank(4, body.formatted("AYU-Gold", "-1", "10000"))).isEqualTo(422);
		assertThat(updateRank(4, body.formatted("AYU-Gold", "null", "10000"))).isEqualTo(422);
		assertThat(updateRank(4, body.formatted("AYU-Gold", "90000", "10.5"))).isEqualTo(422);
		assertThat(updateRank(4, "{}")).isEqualTo(422);
		assertThat(updateRank(16, body.formatted("AYU-Gold", "90000", "10000"))).isEqualTo(404);
		assertThat(updateRank(4, body.formatted("AYU-Gold", "95000", "10000"))).isEqualTo(200);
		JsonNode gold = api.get("/admin/ranks", admin).body().get(3);
		assertThat(gold.get("promoBv").asInt()).isEqualTo(95000);
		assertThat(gold.get("giftIcon").asString()).as("kept").isEqualTo("Shirt");
		updateRank(4, body.formatted("AYU-Gold", "90000", "10000"));
	}

	// ---------- payouts ----------

	@Test
	void releasingPaysEveryIncomeOnceAndSkipsBlockedMembers() {
		bonanza(me, "1000");
		bonanza(left, "500");
		giveGift(me);
		jdbc.sql("UPDATE members SET block_withdrawal = TRUE WHERE code = :c").param("c", left).update();
		JsonNode upcoming = api.get("/admin/payouts/upcoming", admin).body();
		assertThat(upcoming.valueStream().map(row -> row.get("id").asString())).containsExactly(me, left);
		assertThat(upcoming.get(0).get("total").asInt()).isEqualTo(930);
		assertThat(upcoming.get(0).get("incomeCount").asInt()).isEqualTo(2);
		assertThat(upcoming.get(0).get("bank").isNull()).isTrue();
		assertThat(upcoming.get(1).get("onHold").asBoolean()).isTrue();

		List<Integer> released = IntStream.range(0, 6).parallel()
			.mapToObj(i -> api.post("/admin/payouts/release", null, admin).body().get("released").asInt()).toList();
		assertThat(released).containsOnlyOnce(2).contains(0);
		assertThat(balance()).isEqualTo("930.00");
		assertThat(mine("/incomes?status=paid").body()).hasSize(2);
		JsonNode payouts = api.get("/admin/payouts", admin).body();
		assertThat(payouts.get("incomes")).hasSize(3);
		assertThat(payouts.get("incomes").get(0).get("memberName").asString()).startsWith("Buyer");
		assertThat(payouts.at("/totals/gross").asInt()).isEqualTo(1500);
		assertThat(payouts.at("/totals/net").asInt()).isEqualTo(1395);
		assertThat(payouts.at("/totals/unpaid").asInt()).isEqualTo(465);
		assertThat(mine("/wallet/ledger").body().get(0).get("source").asString()).isEqualTo("bonanza");
		assertThat(api.get("/admin/transactions?category=Income&memberId=" + me, admin).body()).hasSize(1);

		Reply held = api.post("/admin/payouts/release", null, admin);
		assertThat(held.body().get("released").asInt()).isZero();
		assertThat(held.body().get("held").asInt()).isEqualTo(1);
		jdbc.sql("UPDATE members SET block_withdrawal = FALSE WHERE code = :c").param("c", left).update();
		assertThat(api.post("/admin/payouts/release", null, admin).body().get("released").asInt()).isEqualTo(1);
		assertThat(jdbc.sql("SELECT count(*) FROM payout_runs").query(Integer.class).single()).isEqualTo(2);
		assertThat(api.post("/admin/payouts/release", null, token).status()).isEqualTo(403);
	}

	@Test
	void upcomingShowsTheAccountAndPendingWithdrawals() {
		assertThat(api.send("PATCH", "/admin/members/" + me, """
				{"bank":{"accountName":"Buyer","accountNumber":"50100234567812","ifsc":"HDFC0000456","bankName":"HDFC Bank","branch":"Lucknow","accountType":"savings"}}""",
				admin).status()).isEqualTo(200);
		jdbc.sql("""
				INSERT INTO withdrawals (code, member_id, amount, charges, net, bank_snapshot, status, requested_at)
				SELECT 'WDT' || id, id, 700, 35, 665, '{}', 'PENDING', now() FROM members WHERE code = :c""").param("c", me).update();
		JsonNode row = api.get("/admin/payouts/upcoming", admin).body().get(0);
		assertThat(row.get("bank").asString()).isEqualTo("HDFC Bank · 50100234567812");
		assertThat(row.get("pendingWithdrawal").asInt()).isEqualTo(700);
		assertThat(row.get("unpaidIncome").asInt()).isZero();
		assertThat(row.get("total").asInt()).isEqualTo(700);
		jdbc.sql("DELETE FROM withdrawals WHERE code LIKE 'WDT%'").update();
	}

	@Test
	void aBonanzaIsCheckedAndNotRepeated() {
		String path = "/admin/incomes/bonanza";
		String body = """
				{"memberIds":["%s","%s","%s"],"gross":1500,"description":"Diwali Bonanza"}""".formatted(me, left, me.toLowerCase());
		Reply first = api.send("POST", path, body, admin, "Idempotency-Key", "bonanza-1");
		assertThat(first.status()).as(first.raw().body()).isEqualTo(201);
		assertThat(first.body()).as("named twice, paid once").hasSize(2);
		assertThat(api.send("POST", path, body, admin, "Idempotency-Key", "bonanza-1").body()).isEqualTo(first.body());
		assertThat(mine("/incomes").body()).hasSize(1);
		assertThat(api.get("/admin/incomes?type=bonanza&status=unpaid&memberId=" + left.toLowerCase(), admin).body()).hasSize(1);

		for (String wrong : List.of("{\"memberIds\":[],\"gross\":10,\"description\":\"x\"}", "{\"gross\":10,\"description\":\"x\"}",
				"{\"memberIds\":[\"" + me + "\"],\"gross\":-10,\"description\":\"x\"}",
				"{\"memberIds\":[\"" + me + "\"],\"gross\":10}")) {
			assertThat(api.post(path, wrong, admin).status()).as(wrong).isEqualTo(422);
		}
		Reply unknown = api.post(path, "{\"memberIds\":[\"" + me + "\",\"AYU999999\"],\"gross\":10,\"description\":\"x\"}", admin);
		assertThat(unknown.status()).isEqualTo(404);
		assertThat(unknown.text("message")).isEqualTo("Member not found: AYU999999");
		assertThat(mine("/incomes").body()).as("all or nobody").hasSize(1);
	}

	@Test
	void othersCannotReadMyIncome() {
		String other = signIn(left);
		for (String path : List.of("/incomes", "/matching", "/rewards")) {
			assertThat(api.get("/members/" + me + path, other).status()).as(path).isEqualTo(403);
			assertThat(api.get("/members/" + me + path, null).status()).as(path).isEqualTo(401);
		}
		for (String path : List.of("/admin/payouts", "/admin/payouts/upcoming", "/admin/incomes", "/admin/ranks", "/admin/rewards")) {
			assertThat(api.get(path, token).status()).as(path).isEqualTo(403);
		}
	}

	// ---------- helpers ----------

	private void set(String key, String value) {
		jdbc.sql("UPDATE plan_settings SET value = :value WHERE key = :key").param("value", value).param("key", key).update();
	}

	private void frequency(String value, LocalDate from) {
		if (from.getYear() == 2000) {
			jdbc.sql("DELETE FROM setting_history WHERE key = 'matching.frequency'").update();
			set("matching.frequency", value);
			jdbc.sql("DELETE FROM setting_history WHERE key = 'matching.frequency'").update();
		}
		jdbc.sql("INSERT INTO setting_history (key, starts_on, value) VALUES ('matching.frequency', :from, :value)")
			.param("from", from).param("value", value).update();
	}

	private void confirmedOn(LocalDate date) {
		jdbc.sql("DELETE FROM setting_history WHERE key = 'plan.confirmed'").update();
		jdbc.sql("INSERT INTO setting_history (key, starts_on, value) VALUES ('plan.confirmed', :date, 'true')").param("date", date).update();
	}

	/** @return the Monday of the first week to close */
	private LocalDate confirmedWeeksAgo(int weeks) {
		confirmedOn(thisWeek.minusWeeks(weeks));
		return thisWeek.minusWeeks(weeks);
	}

	private void activate(String code) {
		jdbc.sql("UPDATE members SET status = 'ACTIVE', activated_at = now() WHERE code = :c").param("c", code).update();
	}

	private void activatePackage(String code) {
		assertThat(api.post("/admin/activations", "{\"memberId\":\"%s\",\"packageId\":\"starter\"}".formatted(code), admin).status())
			.isEqualTo(201);
	}

	private void post(String buyer, long volume, LocalDate day) {
		post(buyer, volume, "0", day);
	}

	private void post(String buyer, long volume, String dp, LocalDate day) {
		clock.fixed = day.atTime(LocalTime.NOON).atZone(BusinessTime.ZONE).toInstant();
		try {
			transactions.executeWithoutResult(status -> bv.post(new BvLedger.Posting(id(buyer), BvLedger.Source.ADJUSTMENT,
					"T" + next(), volume, BigDecimal.ZERO, new BigDecimal(dp))));
		}
		finally {
			clock.fixed = null;
		}
	}

	private long id(String code) {
		return jdbc.sql("SELECT id FROM members WHERE code = :c").param("c", code).query(Long.class).single();
	}

	private int rank(String code) {
		return jdbc.sql("SELECT rank_level FROM members WHERE code = :c").param("c", code).query(Integer.class).single();
	}

	private String carry(String code) {
		return jdbc.sql("SELECT carry_forward_left_bv || '/' || carry_forward_right_bv FROM members WHERE code = :c")
			.param("c", code).query(String.class).single();
	}

	private void giveRank(String code, int level, LocalDate day) {
		jdbc.sql("UPDATE members SET rank_level = :level WHERE code = :c").param("level", level).param("c", code).update();
		jdbc.sql("""
				INSERT INTO member_ranks (code, member_id, rank_level, achieved_at, gift)
				VALUES ('RWD' || nextval('member_rank_code_seq'), :member, :level, :day::date::timestamp AT TIME ZONE 'Asia/Kolkata', 'Mug')""")
			.param("member", id(code)).param("level", level).param("day", day).update();
	}

	private void giveGift(String code) {
		jdbc.sql("""
				INSERT INTO incomes (code, member_id, type, description, income_date, gross, tds, admin_charge, net, gift, source_key)
				VALUES ('GIFT' || :id, :id, 'rank-award', 'Gift', now(), 0, 0, 0, 0, 'Mug', 'GIFT:' || :id)""").param("id", id(code)).update();
	}

	private void monthBv(String code, LocalDate month, long leftBv, long rightBv) {
		jdbc.sql("INSERT INTO member_period_bv (member_id, period_type, period_start, left_bv, right_bv) VALUES (:id, 'MONTH', :month, :l, :r)")
			.param("id", id(code)).param("month", month).param("l", leftBv).param("r", rightBv).update();
	}

	/** Four test products, 200 BV, paid from the wallet. */
	private String orderBy(String code) {
		String current = me;
		me = code;
		try {
			fund("1000");
			return api.post("/payments/create-order", order(product(9), 4, "WALLET", ""), signIn(code)).text("id");
		}
		finally {
			me = current;
		}
	}

	private void deliver(String order) {
		setOrder(order, "delivered");
	}

	private void setOrder(String order, String status) {
		Reply reply = api.send("PUT", "/admin/orders/" + order + "/status", "{\"status\":\"%s\"}".formatted(status), admin);
		assertThat(reply.status()).as(reply.raw().body()).isEqualTo(200);
	}

	private void bonanza(String code, String gross) {
		Reply reply = api.post("/admin/incomes/bonanza",
				"{\"memberIds\":[\"%s\"],\"gross\":%s,\"description\":\"Test\"}".formatted(code, gross), admin);
		assertThat(reply.status()).as(reply.raw().body()).isEqualTo(201);
	}

	private Reply run(String type, LocalDate start) {
		return api.post("/admin/closings/run", closing(type, start), admin);
	}

	private Reply preview(String type, LocalDate start) {
		return api.post("/admin/closings/preview", closing(type, start), admin);
	}

	private static String closing(String type, LocalDate start) {
		return "{\"type\":\"%s\",\"periodStart\":%s}".formatted(type, start == null ? "null" : "\"" + start + "\"");
	}

	private int updateRank(int level, String body) {
		return api.send("PUT", "/admin/ranks/" + level, body, admin).status();
	}

	private static String figures(JsonNode income) {
		return income.get("gross").asInt() + "/" + income.get("tds").asInt() + "/" + income.get("adminCharge").asInt() + "/"
				+ income.get("net").asInt();
	}

	private static void assertRow(JsonNode row, int... expected) {
		List<Integer> actual = new ArrayList<>();
		for (String field : List.of("leftBv", "rightBv", "matchedBv", "carryLeft", "carryRight", "amount", "cappedAmount")) {
			actual.add(row.get(field).asInt());
		}
		assertThat(actual).containsExactly(IntStream.of(expected).boxed().toArray(Integer[]::new));
	}

}
