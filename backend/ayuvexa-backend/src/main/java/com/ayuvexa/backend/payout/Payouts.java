package com.ayuvexa.backend.payout;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import com.ayuvexa.backend.auth.CurrentUser;
import com.ayuvexa.backend.common.AuditLog;
import com.ayuvexa.backend.common.FieldEncryption;
import com.ayuvexa.backend.compensation.IncentiveType;
import com.ayuvexa.backend.compensation.Income;
import com.ayuvexa.backend.compensation.IncomeReader;
import com.ayuvexa.backend.compensation.PlanSettings;
import com.ayuvexa.backend.wallet.WalletLedger;
import com.ayuvexa.backend.wallet.WalletType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Moves earned income into the members' wallets, when an administrator says so. */
@Service
class Payouts {

	private final JdbcClient jdbc;
	private final IncomeReader incomes;
	private final WalletLedger wallets;
	private final PlanSettings settings;
	private final FieldEncryption encryption;
	private final AuditLog audit;

	Payouts(JdbcClient jdbc, IncomeReader incomes, WalletLedger wallets, PlanSettings settings,
			FieldEncryption encryption, AuditLog audit) {
		this.jdbc = jdbc;
		this.incomes = incomes;
		this.wallets = wallets;
		this.settings = settings;
		this.encryption = encryption;
		this.audit = audit;
	}

	record Totals(BigDecimal gross, BigDecimal tds, BigDecimal adminCharge, BigDecimal net, BigDecimal unpaid) {
	}

	record Overview(List<Income> incomes, Totals totals) {
	}

	/** @param held incomes that stay unpaid because the member's payouts or withdrawals are blocked */
	record Released(int released, int held) {
	}

	record Upcoming(String id, String memberName, String mobile, String bank, BigDecimal unpaidIncome, int incomeCount,
			BigDecimal pendingWithdrawal, boolean onHold, BigDecimal total) {
	}

	private record Due(long id, String code, long memberId, String type, String description, BigDecimal net, boolean held) {
	}

	Overview overview() {
		List<Income> all = incomes.all(new IncomeReader.Filter(null, null, null));
		return new Overview(all, new Totals(sum(all, Income::gross), sum(all, Income::tds), sum(all, Income::adminCharge),
				sum(all, Income::net), sum(all.stream().filter(income -> income.status().equals("unpaid")).toList(), Income::net)));
	}

	/**
	 * Locking the incomes makes a second release at the same moment wait, and then find nothing left to pay.
	 * Wallets are taken in the order of their IDs, like everywhere else.
	 */
	@Transactional
	Released release(CurrentUser admin) {
		List<Due> due = jdbc.sql("""
				SELECT i.id, i.code, i.member_id, i.type, i.description, i.net, (m.block_payout OR m.block_withdrawal) AS held
				FROM incomes i JOIN members m ON m.id = i.member_id
				JOIN wallets w ON w.member_id = i.member_id AND w.type = 'INCOME'
				WHERE i.status = 'UNPAID' ORDER BY w.id, i.id FOR UPDATE OF i""").query(Due.class).list();
		List<Due> payable = due.stream().filter(income -> !income.held()).toList();
		int held = due.size() - payable.size();
		if (payable.isEmpty()) {
			return new Released(0, held);
		}
		BigDecimal total = sum(payable, Due::net);
		long run = jdbc.sql("""
				INSERT INTO payout_runs (released_by, released_at, income_count, held_count, net_total)
				VALUES (:admin, now(), :count, :held, :total) RETURNING id""")
			.param("admin", admin.userId())
			.param("count", payable.size())
			.param("held", held)
			.param("total", total)
			.query(Long.class)
			.single();
		jdbc.sql("UPDATE incomes SET status = 'PAID', payout_run_id = :run WHERE id = ANY(:ids)")
			.param("run", run).param("ids", payable.stream().map(Due::id).toArray(Long[]::new)).update();
		BigDecimal sharePercent = settings.load().number("shopping.income_share_pct");
		// All income wallets before all shopping wallets, because that is the order of their IDs
		credit(payable, WalletType.INCOME, income -> income.net().subtract(shoppingShare(income, sharePercent)));
		credit(payable, WalletType.SHOPPING, income -> shoppingShare(income, sharePercent));
		audit.record(admin, "payout.release", "payout-run", String.valueOf(run), null,
				Map.of("released", payable.size(), "held", held, "netTotal", total));
		return new Released(payable.size(), held);
	}

	private void credit(List<Due> payable, WalletType wallet, Function<Due, BigDecimal> part) {
		for (Due income : payable) {
			BigDecimal amount = part.apply(income);
			// A rank award is a gift: there is nothing to credit
			if (amount.signum() > 0) {
				wallets.credit(income.memberId(), wallet, amount,
						new WalletLedger.Event(income.type(), income.code(), income.description()));
			}
		}
	}

	/** Whole rupees, after the deductions. */
	private static BigDecimal shoppingShare(Due income, BigDecimal percent) {
		return !IncentiveType.sharedWithShopping(income.type()) ? BigDecimal.ZERO
				: income.net().multiply(percent).movePointLeft(2).setScale(0, RoundingMode.DOWN);
	}

	/** What each member is still owed: income to release and withdrawals to pay. */
	List<Upcoming> upcoming() {
		return jdbc.sql("""
				SELECT m.code, m.name, m.mobile, b.bank_name, b.account_encrypted, COALESCE(i.net, 0) AS unpaid,
				       COALESCE(i.count, 0) AS income_count, COALESCE(w.amount, 0) AS withdrawal,
				       (m.block_payout OR m.block_withdrawal) AS held
				FROM (SELECT member_id, SUM(net) AS net, count(*) AS count FROM incomes WHERE status = 'UNPAID' GROUP BY member_id) i
				FULL JOIN (SELECT member_id, SUM(amount) AS amount FROM withdrawals WHERE status = 'PENDING' GROUP BY member_id) w
				  ON w.member_id = i.member_id
				JOIN members m ON m.id = COALESCE(i.member_id, w.member_id)
				LEFT JOIN member_bank_accounts b ON b.member_id = m.id
				ORDER BY COALESCE(i.net, 0) + COALESCE(w.amount, 0) DESC, m.id""")
			.query((row, n) -> {
				String code = row.getString("code");
				String account = encryption.decrypt(row.getBytes("account_encrypted"), "bank:" + code);
				BigDecimal unpaid = row.getBigDecimal("unpaid");
				BigDecimal withdrawal = row.getBigDecimal("withdrawal");
				return new Upcoming(code, row.getString("name"), row.getString("mobile"),
						account == null || account.isBlank() ? null : row.getString("bank_name") + " · " + account, unpaid,
						row.getInt("income_count"), withdrawal, row.getBoolean("held"), unpaid.add(withdrawal));
			})
			.list();
	}

	private static <T> BigDecimal sum(List<T> rows, Function<T, BigDecimal> amount) {
		return rows.stream().map(amount).reduce(BigDecimal.ZERO, BigDecimal::add);
	}

}
