package com.ayuvexa.backend.admin;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.IntStream;

import com.ayuvexa.backend.common.BusinessTime;
import com.ayuvexa.backend.member.MemberReader;
import com.ayuvexa.backend.member.MemberView;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The administrator's first page. The database adds up each day; the rest is adding days together. */
@Service
class AdminDashboard {

	private static final int MONTHS = 6;
	private static final int WEEKS = 8;
	private static final int REGIONS = 4;
	private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH);
	private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH);
	/** Paid and not cancelled. */
	private static final String SOLD = "status IN ('CONFIRMED', 'SHIPPED', 'DELIVERED')";

	private final JdbcClient jdbc;
	private final MemberReader members;
	private final Clock clock;

	AdminDashboard(JdbcClient jdbc, MemberReader members, Clock clock) {
		this.jdbc = jdbc;
		this.members = members;
		this.clock = clock;
	}

	record Amount(BigDecimal total, BigDecimal today) {
	}

	/** @param deductions TDS and admin charges taken from incomes */
	record Cards(Amount income, Amount spend, BigDecimal withdrawalToday, long registrationsToday, long paidToday,
			long freeToday, long totalMembers, long activeMembers, long inactiveMembers, long blockedMembers,
			BigDecimal requestedWithdrawal, BigDecimal paidWithdrawal, BigDecimal unpaidWithdrawal,
			BigDecimal unrequestedWithdrawal, Amount deductions) {
	}

	record Point(String label, BigDecimal value) {
	}

	record Turnover(List<Point> month, List<Point> week) {
	}

	record Orders(List<Point> series, BigDecimal current, BigDecimal previous) {
	}

	record Year(long joinings, long activations, BigDecimal activationAmount, long orders, BigDecimal sales,
			BigDecimal bv, BigDecimal payouts, BigDecimal incomes, long rewards) {
	}

	record Pending(int joinRequests, int kyc, int withdrawals, int fundRequests, int orders, int deliveries,
			int rewards, int tickets, int enquiries) {
	}

	record Dashboard(Cards cards, Turnover turnover, Orders orders, List<Point> regions, Map<String, Year> yearly,
			Pending pending, List<MemberView> recentMembers) {
	}

	private record Day(LocalDate day, long count, BigDecimal amount, BigDecimal other) {
	}

	private record MemberCounts(long total, long active, long inactive, long blocked, long activatedToday, long freeToday) {
	}

	private record Withdrawn(BigDecimal requested, BigDecimal paid, BigDecimal unpaid, BigDecimal unrequested) {
	}

	/** One transaction, so that the figures belong to the same moment. */
	@Transactional(readOnly = true)
	Dashboard load() {
		LocalDate today = BusinessTime.today(clock);
		List<Day> orders = days("placed_at", "total_dp", "total_bv", "orders WHERE " + SOLD);
		List<Day> activations = days("activated_at", "amount", "0", "activations");
		List<Day> payouts = days("processed_at", "net", "0", "withdrawals WHERE status = 'APPROVED'");
		List<Day> incomes = days("income_date", "net", "tds + admin_charge", "incomes WHERE status <> 'CANCELLED'");
		List<Day> joinings = days("joined_at", "0", "0", "members");
		List<Day> rewards = days("achieved_at", "0", "0", "member_ranks");

		List<Day> turnover = new ArrayList<>(orders);
		turnover.addAll(activations);
		Predicate<LocalDate> isToday = today::equals;
		MemberCounts counts = memberCounts(today);
		Withdrawn withdrawn = withdrawn();
		BigDecimal paidToday = sum(payouts, isToday, Day::amount);
		Cards cards = new Cards(new Amount(sum(turnover, day -> true, Day::amount), sum(turnover, isToday, Day::amount)),
				new Amount(sum(payouts, day -> true, Day::amount), paidToday), paidToday, count(joinings, isToday),
				counts.activatedToday(), counts.freeToday(), counts.total(), counts.active(), counts.inactive(),
				counts.blocked(), withdrawn.requested(), withdrawn.paid(), withdrawn.unpaid(), withdrawn.unrequested(),
				new Amount(sum(incomes, day -> true, Day::other), sum(incomes, isToday, Day::other)));

		LocalDate month = BusinessTime.monthStart(today);
		LocalDate week = BusinessTime.weekStart(today);
		List<Point> ordersByMonth = byMonth(month, orders, day -> BigDecimal.valueOf(day.count()));
		Map<String, Year> yearly = new LinkedHashMap<>();
		for (int year = today.getYear(); year > today.getYear() - 3; year--) {
			int wanted = year;
			Predicate<LocalDate> inYear = day -> day.getYear() == wanted;
			yearly.put(String.valueOf(year), new Year(count(joinings, inYear), count(activations, inYear),
					sum(activations, inYear, Day::amount), count(orders, inYear), sum(orders, inYear, Day::amount),
					sum(orders, inYear, Day::other), sum(payouts, inYear, Day::amount), sum(incomes, inYear, Day::amount),
					count(rewards, inYear)));
		}
		return new Dashboard(cards,
				new Turnover(byMonth(month, turnover, Day::amount), series(IntStream.range(0, WEEKS)
					.mapToObj(i -> week.minusWeeks(WEEKS - 1L - i)).toList(), start -> start.plusWeeks(1), DAY, turnover, Day::amount)),
				new Orders(ordersByMonth, ordersByMonth.get(MONTHS - 1).value(), ordersByMonth.get(MONTHS - 2).value()),
				regions(), yearly, pending(), members.newest(6));
	}

	/** Totals per calendar day in India. The arguments are fixed texts from this class. */
	private List<Day> days(String date, String amount, String other, String from) {
		return jdbc.sql("SELECT (" + date + " AT TIME ZONE 'Asia/Kolkata')::date AS day, count(*) AS count, SUM(" + amount
				+ ")::numeric AS amount, SUM(" + other + ")::numeric AS other FROM " + from + " GROUP BY 1").query(Day.class).list();
	}

	private MemberCounts memberCounts(LocalDate today) {
		return jdbc.sql("""
				SELECT count(*) AS total, count(*) FILTER (WHERE status = 'ACTIVE' AND NOT block_login) AS active,
				       count(*) FILTER (WHERE status <> 'ACTIVE' AND NOT block_login) AS inactive,
				       count(*) FILTER (WHERE block_login) AS blocked,
				       count(*) FILTER (WHERE (activated_at AT TIME ZONE 'Asia/Kolkata')::date = :today) AS activated_today,
				       count(*) FILTER (WHERE status <> 'ACTIVE' AND (joined_at AT TIME ZONE 'Asia/Kolkata')::date = :today) AS free_today
				FROM members""").param("today", today).query(MemberCounts.class).single();
	}

	private Withdrawn withdrawn() {
		return jdbc.sql("""
				SELECT COALESCE(SUM(amount) FILTER (WHERE status <> 'REJECTED'), 0) AS requested,
				       COALESCE(SUM(amount) FILTER (WHERE status = 'APPROVED'), 0) AS paid,
				       COALESCE(SUM(amount) FILTER (WHERE status = 'PENDING'), 0) AS unpaid,
				       (SELECT COALESCE(SUM(balance), 0) FROM wallets WHERE type = 'INCOME') AS unrequested
				FROM withdrawals""").query(Withdrawn.class).single();
	}

	private Pending pending() {
		return jdbc.sql("""
				SELECT (SELECT count(*) FROM join_requests WHERE status = 'PENDING') AS join_requests,
				       (SELECT count(*) FROM members WHERE kyc_status = 'PENDING') AS kyc,
				       (SELECT count(*) FROM withdrawals WHERE status = 'PENDING') AS withdrawals,
				       (SELECT count(*) FROM fund_requests WHERE status = 'PENDING') AS fund_requests,
				       (SELECT count(*) FROM orders WHERE status = 'CONFIRMED') AS orders,
				       (SELECT count(*) FROM activations WHERE delivery_status <> 'DELIVERED') AS deliveries,
				       (SELECT count(*) FROM member_ranks WHERE delivery_status = 'PENDING') AS rewards,
				       (SELECT count(*) FROM support_tickets WHERE status = 'OPEN') AS tickets,
				       (SELECT count(*) FROM enquiries WHERE status = 'OPEN') AS enquiries""").query(Pending.class).single();
	}

	private List<Point> regions() {
		return jdbc.sql("""
				WITH state AS (
				  SELECT COALESCE(NULLIF(state, ''), 'Unknown') AS label, count(*) AS members FROM members GROUP BY 1
				), ranked AS (
				  SELECT label, members, LEAST(row_number() OVER (ORDER BY members DESC, label), :other) AS place FROM state
				)
				SELECT CASE WHEN place < :other THEN max(label) ELSE 'Other' END AS label, SUM(members) AS value
				FROM ranked GROUP BY place ORDER BY place""")
			.param("other", REGIONS + 1).query(Point.class).list();
	}

	private static List<Point> byMonth(LocalDate thisMonth, List<Day> days, Function<Day, BigDecimal> value) {
		return series(IntStream.range(0, MONTHS).mapToObj(i -> thisMonth.minusMonths(MONTHS - 1L - i)).toList(),
				start -> start.plusMonths(1), MONTH, days, value);
	}

	private static List<Point> series(List<LocalDate> starts, Function<LocalDate, LocalDate> next, DateTimeFormatter label,
			List<Day> days, Function<Day, BigDecimal> value) {
		return starts.stream().map(start -> new Point(label.format(start),
				sum(days, day -> !day.isBefore(start) && day.isBefore(next.apply(start)), value))).toList();
	}

	private static BigDecimal sum(List<Day> days, Predicate<LocalDate> when, Function<Day, BigDecimal> value) {
		return days.stream().filter(day -> when.test(day.day())).map(value).reduce(BigDecimal.ZERO, BigDecimal::add);
	}

	private static long count(List<Day> days, Predicate<LocalDate> when) {
		return days.stream().filter(day -> when.test(day.day())).mapToLong(Day::count).sum();
	}

}
