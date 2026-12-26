package com.ayuvexa.backend.member;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.IntStream;

import com.ayuvexa.backend.common.BusinessTime;
import com.ayuvexa.backend.compensation.IncentiveType;
import com.ayuvexa.backend.compensation.Income;
import com.ayuvexa.backend.compensation.IncomeReader;
import com.ayuvexa.backend.compensation.PlanSettings;
import com.ayuvexa.backend.compensation.Ranks;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/** The member panel's first page. */
@Service
class DashboardService {

	private static final int MONTHS = 6;

	private final JdbcClient jdbc;
	private final MemberReader reader;
	private final Ranks ranks;
	private final IncomeReader incomes;
	private final PlanSettings settings;
	private final Clock clock;

	DashboardService(JdbcClient jdbc, MemberReader reader, Ranks ranks, IncomeReader incomes, PlanSettings settings,
			Clock clock) {
		this.jdbc = jdbc;
		this.reader = reader;
		this.ranks = ranks;
		this.incomes = incomes;
		this.settings = settings;
		this.clock = clock;
	}

	record PackageInfo(String name, BigDecimal amount, long bv) {
	}

	record Team(int total, int active, int inactive, int left, int right, int direct, int directActive) {
	}

	record Bv(long self, long left, long right, long carryLeft, long carryRight, long matched) {
	}

	record Point(String label, BigDecimal value) {
	}

	record TypeTotal(@JsonUnwrapped IncentiveType type, BigDecimal total, BigDecimal unpaid) {
	}

	record Dashboard(MemberView member, boolean canViewIncome, BigDecimal totalEarnings, BigDecimal unpaidEarnings,
			BigDecimal walletBalance, BigDecimal topupBalance,
			@JsonProperty("package") PackageInfo packageInfo, Team team, Bv bv, Ranks.RankProgress rank, List<Point> incomeSeries, List<TypeTotal> incomeByType,
			List<Income> recentIncomes, List<MemberView> recentJoinees) {
	}

	private record Counts(int active, int direct, int directActive, long matched, BigDecimal income, BigDecimal topup) {
	}

	private record Sums(BigDecimal total, BigDecimal unpaid) {

		static final Sums ZERO = new Sums(BigDecimal.ZERO, BigDecimal.ZERO);

		Sums plus(Sums other) {
			return new Sums(total.add(other.total), unpaid.add(other.unpaid));
		}

	}

	Dashboard of(String code, boolean canViewIncome) {
		MemberView member = reader.get(code);
		Counts counts = jdbc.sql("""
				WITH RECURSIVE down AS (
				  SELECT c.id, c.status FROM members c JOIN members root ON root.id = c.parent_id WHERE root.code = :code
				  UNION ALL
				  SELECT c.id, c.status FROM down JOIN members c ON c.parent_id = down.id
				), me AS (SELECT id FROM members WHERE code = :code)
				SELECT (SELECT count(*) FROM down WHERE status = 'ACTIVE') AS active,
				       (SELECT count(*) FROM members WHERE sponsor_id = me.id) AS direct,
				       (SELECT count(*) FROM members WHERE sponsor_id = me.id AND status = 'ACTIVE') AS direct_active,
				       (SELECT COALESCE(SUM(matched_bv), 0) FROM matching_closings WHERE member_id = me.id) AS matched,
				       COALESCE((SELECT balance FROM wallets WHERE member_id = me.id AND type = 'INCOME'), 0) AS income,
				       COALESCE((SELECT balance FROM wallets WHERE member_id = me.id AND type = 'TOPUP'), 0) AS topup
				FROM me""").param("code", code).query(Counts.class).single();
		Map<String, Sums> byType = canViewIncome ? incomeByType(code) : Map.of();
		Sums all = byType.values().stream().reduce(Sums.ZERO, Sums::plus);
		int total = member.leftCount() + member.rightCount();
		return new Dashboard(member, canViewIncome, all.total(), all.unpaid(), counts.income(), counts.topup(),
				activation(code),
				new Team(total, counts.active(), total - counts.active(), member.leftCount(), member.rightCount(),
						counts.direct(), counts.directActive()),
				new Bv(member.selfBv(), member.leftBv(), member.rightBv(), member.carryForwardLeftBv(),
						member.carryForwardRightBv(), counts.matched()),
				ranks.progress(code), monthlySeries(canViewIncome ? incomeByMonth(code) : Map.of()),
				incentiveTypes(byType).stream().map(type -> {
					Sums sums = byType.getOrDefault(type.id(), Sums.ZERO);
					return new TypeTotal(type, sums.total(), sums.unpaid());
				}).toList(), canViewIncome ? incomes.recent(code, 5) : List.of(), reader.recentJoinees(code, 5));
	}

	/** The types that can be earned, and those that no longer can but were. */
	private List<IncentiveType> incentiveTypes(Map<String, Sums> earned) {
		List<IncentiveType> active = IncentiveType.active(settings.load());
		return IncentiveType.ALL.stream().filter(type -> active.contains(type) || earned.containsKey(type.id())).toList();
	}

	private PackageInfo activation(String code) {
		return jdbc.sql("""
				SELECT a.package_name AS name, a.amount, a.bv FROM activations a JOIN members m ON m.id = a.member_id
				WHERE m.code = :code ORDER BY a.activated_at DESC LIMIT 1""")
			.param("code", code).query(PackageInfo.class).optional().orElse(null);
	}

	private Map<String, Sums> incomeByType(String code) {
		Map<String, Sums> result = new HashMap<>();
		jdbc.sql("""
				SELECT i.type, SUM(i.net) AS total, COALESCE(SUM(i.net) FILTER (WHERE i.status = 'UNPAID'), 0) AS unpaid
				FROM incomes i JOIN members m ON m.id = i.member_id
				WHERE m.code = :code AND i.status <> 'CANCELLED' GROUP BY i.type""")
			.param("code", code)
			.query(row -> {
				result.put(row.getString("type"), new Sums(row.getBigDecimal("total"), row.getBigDecimal("unpaid")));
			});
		return result;
	}

	private Map<LocalDate, BigDecimal> incomeByMonth(String code) {
		Map<LocalDate, BigDecimal> result = new HashMap<>();
		jdbc.sql("""
				SELECT date_trunc('month', i.income_date AT TIME ZONE 'Asia/Kolkata')::date AS month, SUM(i.net) AS total
				FROM incomes i JOIN members m ON m.id = i.member_id
				WHERE m.code = :code AND i.status <> 'CANCELLED' GROUP BY 1""")
			.param("code", code)
			.query(row -> {
				result.put(row.getObject("month", LocalDate.class), row.getBigDecimal("total"));
			});
		return result;
	}

	private List<Point> monthlySeries(Map<LocalDate, BigDecimal> totals) {
		LocalDate thisMonth = BusinessTime.monthStart(BusinessTime.today(clock));
		return IntStream.range(0, MONTHS).mapToObj(i -> thisMonth.minusMonths(MONTHS - 1L - i))
			.map(month -> new Point(month.getMonth().getDisplayName(TextStyle.SHORT, Locale.ENGLISH),
					totals.getOrDefault(month, BigDecimal.ZERO)))
			.toList();
	}

}
