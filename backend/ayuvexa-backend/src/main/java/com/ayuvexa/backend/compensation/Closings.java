package com.ayuvexa.backend.compensation;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

import com.ayuvexa.backend.auth.CurrentUser;
import com.ayuvexa.backend.common.AuditLog;
import com.ayuvexa.backend.common.BusinessTime;
import com.ayuvexa.backend.common.Json;
import com.ayuvexa.backend.common.error.ApiException;
import com.ayuvexa.backend.compensation.ClosingType.Period;
import com.ayuvexa.backend.network.BinaryTree;
import com.fasterxml.jackson.annotation.JsonInclude;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/** Previews and runs closings. A period is closed completely or not at all, and only once. */
@Service
public class Closings {

	private static final Logger log = LoggerFactory.getLogger(Closings.class);

	/**
	 * @param status {@code done} or {@code failed}; absent in a preview
	 * @param payoutPercent gross as a share of the period's sales; null when nothing was sold
	 */
	record Report(String type, LocalDate periodStart, LocalDate periodEnd,
			@JsonInclude(JsonInclude.Include.NON_NULL) String status, int members, long matchedBv, BigDecimal gross,
			BigDecimal cappedAmount, BigDecimal periodSales, BigDecimal payoutPercent,
			@JsonInclude(JsonInclude.Include.NON_NULL) Instant finishedAt) {
	}

	private final JdbcClient jdbc;
	private final TransactionTemplate transaction;
	private final BinaryTree tree;
	private final ClosingSchedule schedule;
	private final MatchingClosing matching;
	private final MonthlyClosing monthly;
	private final PlanSettings settings;
	private final AuditLog audit;
	private final JsonMapper json;
	private final Clock clock;

	Closings(JdbcClient jdbc, TransactionTemplate transaction, BinaryTree tree, ClosingSchedule schedule,
			MatchingClosing matching, MonthlyClosing monthly, PlanSettings settings, AuditLog audit, JsonMapper json,
			Clock clock) {
		this.jdbc = jdbc;
		this.transaction = transaction;
		this.tree = tree;
		this.schedule = schedule;
		this.matching = matching;
		this.monthly = monthly;
		this.settings = settings;
		this.audit = audit;
		this.json = json;
		this.clock = clock;
	}

	/** Closes every period that is due, oldest first. @return how many */
	public int runDueMatching() {
		return runDue(schedule::nextMatching);
	}

	/** Does nothing while a matching closing is still due, because that one failed. */
	public int runDueMonthly() {
		if (schedule.nextMatching().isPresent()) {
			log.warn("The monthly closing waits until all matching closings are done");
			return 0;
		}
		return runDue(schedule::nextMonthly);
	}

	private int runDue(Supplier<Optional<Period>> next) {
		int closed = 0;
		for (Optional<Period> due = next.get(); due.isPresent(); due = next.get()) {
			close(due.get());
			closed++;
		}
		return closed;
	}

	/** Changes nothing. Works for the current period too, and before the plan is confirmed. */
	Report preview(Period period) {
		if (period.start().isAfter(BusinessTime.today(clock))) {
			throw ApiException.invalid("This period has not started yet");
		}
		requireOpen(period);
		BigDecimal sales = sales(period);
		return report(period, null, closing(period).calculate(period, settings.load(), sales).totals(), sales, null);
	}

	Report run(CurrentUser admin, Period period) {
		Report report = close(period);
		audit.record(admin, "closing.run", "closing", period.type() + ":" + period.start(), null, report);
		return report;
	}

	List<Report> all() {
		return jdbc.sql("SELECT * FROM closing_runs ORDER BY period_start DESC, id DESC").query((row, n) -> {
			var period = new Period(ClosingType.valueOf(row.getString("run_type")), row.getObject("period_start", LocalDate.class));
			Timestamp finished = row.getTimestamp("finished_at");
			return report(period, Json.lower(row.getString("status")),
					new Closing.Totals(row.getInt("members_processed"), row.getLong("matched_bv"),
							Optional.ofNullable(row.getBigDecimal("total_amount")).orElse(BigDecimal.ZERO),
							row.getBigDecimal("capped_amount")),
					row.getBigDecimal("period_sales"), finished == null ? null : finished.toInstant());
		}).list();
	}

	private Report close(Period period) {
		try {
			return transaction.execute(status -> calculateAndSave(period));
		}
		catch (ApiException ex) {
			throw ex;
		}
		catch (RuntimeException ex) {
			recordFailure(period);
			throw ex;
		}
	}

	/**
	 * The tree lock does two things: a second run of the same period waits and then finds it closed, and BV
	 * posted just before midnight is complete before it is counted.
	 */
	private Report calculateAndSave(Period period) {
		tree.lock();
		requireNext(period);
		var plan = settings.load();
		BigDecimal sales = sales(period);
		Closing.Result result = closing(period).calculate(period, plan, sales);
		Closing.Totals totals = result.totals();
		Instant now = clock.instant();
		long runId = jdbc.sql("""
				INSERT INTO closing_runs (run_type, period_start, period_end, status, settings, members_processed, total_amount,
				                          matched_bv, capped_amount, period_sales, started_at, finished_at)
				VALUES (:type, :start, :end, 'DONE', :settings::jsonb, :members, :gross, :matched, :capped, :sales, :now, :now)
				ON CONFLICT (run_type, period_start) DO UPDATE SET status = 'DONE', settings = EXCLUDED.settings,
				  members_processed = EXCLUDED.members_processed, total_amount = EXCLUDED.total_amount,
				  matched_bv = EXCLUDED.matched_bv, capped_amount = EXCLUDED.capped_amount,
				  period_sales = EXCLUDED.period_sales, finished_at = EXCLUDED.finished_at
				RETURNING id""")
			.param("type", period.type().name())
			.param("start", period.start())
			.param("end", period.end())
			.param("settings", json.writeValueAsString(plan.raw()))
			.param("members", totals.members())
			.param("gross", totals.gross())
			.param("matched", totals.matchedBv())
			.param("capped", totals.capped())
			.param("sales", sales)
			.param("now", Timestamp.from(now))
			.query(Long.class)
			.single();
		result.save(runId);
		log.info("Closed the {}: {} members, {} gross", period, totals.members(), totals.gross());
		return report(period, "done", totals, sales, now);
	}

	private void recordFailure(Period period) {
		jdbc.sql("""
				INSERT INTO closing_runs (run_type, period_start, period_end, status, settings, started_at)
				VALUES (:type, :start, :end, 'FAILED', :settings::jsonb, now())
				ON CONFLICT (run_type, period_start) DO NOTHING""")
			.param("type", period.type().name())
			.param("start", period.start())
			.param("end", period.end())
			.param("settings", json.writeValueAsString(settings.load().raw()))
			.update();
	}

	private void requireOpen(Period period) {
		if (schedule.isClosed(period)) {
			throw ApiException.conflict("This period has already been closed");
		}
	}

	private void requireNext(Period period) {
		requireOpen(period);
		if (!period.hasEnded(BusinessTime.today(clock))) {
			throw ApiException.invalid("This period has not ended yet");
		}
		LocalDate confirmed = schedule.confirmedOn()
			.orElseThrow(() -> ApiException.conflict("The compensation plan has not been confirmed. Only a preview is possible."));
		Optional<Period> matchingDue = schedule.nextMatching();
		if (!period.type().isMatching() && matchingDue.isPresent()) {
			throw ApiException.conflict("Run the " + matchingDue.get() + " first");
		}
		Optional<Period> next = period.type().isMatching() ? matchingDue : schedule.nextMonthly();
		if (next.isEmpty() || period.start().isBefore(next.get().start())) {
			throw ApiException.conflict("Closings start from " + confirmed + ", when the plan was confirmed");
		}
		if (!next.get().equals(period)) {
			throw ApiException.conflict("Run the " + next.get() + " first");
		}
	}

	private Closing closing(Period period) {
		return period.type().isMatching() ? matching : monthly;
	}

	/** Orders at DP less cancellations, plus joining packages. */
	private BigDecimal sales(Period period) {
		return jdbc.sql("""
				SELECT (SELECT COALESCE(SUM(dp_amount), 0) FROM bv_entries WHERE posted_at >= :from AND posted_at < :to)
				     + (SELECT COALESCE(SUM(amount), 0) FROM activations WHERE activated_at >= :from AND activated_at < :to)""")
			.param("from", Timestamp.from(BusinessTime.startOf(period.start())))
			.param("to", Timestamp.from(BusinessTime.startOf(period.next())))
			.query(BigDecimal.class)
			.single();
	}

	private static Report report(Period period, String status, Closing.Totals totals, BigDecimal sales, Instant finishedAt) {
		BigDecimal percent = sales.signum() <= 0 ? null
				: totals.gross().movePointRight(2).divide(sales, 1, RoundingMode.HALF_UP);
		return new Report(Json.lower(period.type().name()), period.start(), period.end(), status, totals.members(),
				totals.matchedBv(), totals.gross(), totals.capped(), sales, percent, finishedAt);
	}

}
