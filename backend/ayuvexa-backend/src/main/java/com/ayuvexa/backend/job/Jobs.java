package com.ayuvexa.backend.job;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.IntSupplier;

import javax.sql.DataSource;

import com.ayuvexa.backend.catalog.ProductAdmin;
import com.ayuvexa.backend.compensation.Closings;
import com.ayuvexa.backend.payment.Payments;
import com.ayuvexa.backend.payment.RazorpayRefunds;
import com.ayuvexa.backend.wallet.WalletCheck;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * The two scheduled jobs. Tasks are grouped because Cloud Scheduler gives three jobs for free: add a task to a
 * list here, never another scheduler job. Every task must be safe to run again.
 */
@Service
class Jobs {

	private static final Logger log = LoggerFactory.getLogger(Jobs.class);

	/** @param work returns how many things it dealt with */
	private record Task(String name, IntSupplier work) {
	}

	private record Job(int lock, List<Task> tasks) {
	}

	record TaskReport(String name, String status, int count) {
	}

	record Report(String job, String status, List<TaskReport> tasks) {
	}

	private final DataSource dataSource;
	private final Map<String, Job> jobs;

	Jobs(DataSource dataSource, Payments payments, RazorpayRefunds refunds, ProductAdmin products, Closings closings,
			WalletCheck wallets) {
		this.dataSource = dataSource;
		this.jobs = Map.of(
				"payments", new Job(7_002, List.of(new Task("overdue-orders", payments::settleOverdue),
						new Task("refunds", refunds::retryAll))),
				"nightly", new Job(7_003, List.of(new Task("expired-batches", products::removeExpired),
						new Task("matching-closing", closings::runDueMatching),
						new Task("monthly-closing", closings::runDueMonthly), new Task("wallet-check", wallets::run))));
	}

	boolean exists(String name) {
		return jobs.containsKey(name);
	}

	/** A second call while the job is running does nothing. The lock lives and dies with its own connection. */
	Report run(String name) {
		Job job = jobs.get(name);
		try (Connection connection = dataSource.getConnection()) {
			if (!call(connection, "SELECT pg_try_advisory_lock(" + job.lock() + ")")) {
				return new Report(name, "already-running", List.of());
			}
			try {
				return runTasks(name, job);
			}
			finally {
				call(connection, "SELECT pg_advisory_unlock(" + job.lock() + ")");
			}
		}
		catch (SQLException ex) {
			throw new IllegalStateException(ex);
		}
	}

	/** One failed task does not stop the others. */
	private static Report runTasks(String name, Job job) {
		List<TaskReport> reports = new ArrayList<>();
		for (Task task : job.tasks()) {
			try {
				reports.add(new TaskReport(task.name(), "done", task.work().getAsInt()));
			}
			catch (RuntimeException ex) {
				log.error("Task {} of job {} failed", task.name(), name, ex);
				reports.add(new TaskReport(task.name(), "failed", 0));
			}
		}
		boolean failed = reports.stream().anyMatch(report -> report.status().equals("failed"));
		return new Report(name, failed ? "failed" : "done", reports);
	}

	private static boolean call(Connection connection, String sql) throws SQLException {
		try (var statement = connection.createStatement(); var result = statement.executeQuery(sql)) {
			result.next();
			return result.getBoolean(1);
		}
	}

}
