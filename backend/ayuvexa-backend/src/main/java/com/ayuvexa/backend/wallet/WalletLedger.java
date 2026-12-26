package com.ayuvexa.backend.wallet;

import java.math.BigDecimal;
import java.util.Optional;

import com.ayuvexa.backend.common.error.ApiException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The only way to change a wallet balance. Each movement updates the balance and writes a ledger entry in the
 * caller's transaction. The same event (source and reference) cannot be posted to a wallet twice.
 */
@Component
public class WalletLedger {

	/**
	 * @param source see section 5.8 of the specification, for example {@code withdrawal}
	 * @param reference the code of the request or order behind it
	 */
	public record Event(String source, String reference, String description) {
	}

	private record Balance(long id, BigDecimal balance) {
	}

	private final JdbcClient jdbc;

	WalletLedger(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Transactional(propagation = Propagation.MANDATORY)
	public void credit(long memberId, WalletType type, BigDecimal amount, Event event) {
		requirePositive(amount);
		Balance balance = change(memberId, type, amount)
			.orElseThrow(() -> new IllegalStateException("Member " + memberId + " has no " + type + " wallet"));
		record(balance, type, "CREDIT", amount, event);
	}

	/** Refuses to take more than the balance. */
	@Transactional(propagation = Propagation.MANDATORY)
	public void debit(long memberId, WalletType type, BigDecimal amount, Event event) {
		requirePositive(amount);
		Balance balance = change(memberId, type, amount.negate())
			.orElseThrow(() -> ApiException.invalid("Insufficient wallet balance"));
		record(balance, type, "DEBIT", amount, event);
	}

	/**
	 * Call before moving money between two members. Always locking in the same order means two opposite
	 * transfers at the same moment wait for each other instead of deadlocking.
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public void lockAll(long firstMemberId, long secondMemberId) {
		jdbc.sql("SELECT id FROM wallets WHERE member_id IN (:first, :second) ORDER BY id FOR UPDATE")
			.param("first", firstMemberId).param("second", secondMemberId).query(Long.class).list();
	}

	/** Checks and changes the balance in one statement, so simultaneous requests cannot both spend it. */
	private Optional<Balance> change(long memberId, WalletType type, BigDecimal delta) {
		return jdbc.sql("""
				UPDATE wallets SET balance = balance + :delta
				WHERE member_id = :member AND type = :type AND balance + :delta >= 0
				RETURNING id, balance""")
			.param("delta", delta)
			.param("member", memberId)
			.param("type", type.name())
			.query(Balance.class)
			.optional();
	}

	private void record(Balance wallet, WalletType type, String direction, BigDecimal amount, Event event) {
		jdbc.sql("""
				INSERT INTO wallet_entries (code, wallet_id, type, amount, balance_after, source, ref, description, entry_date)
				VALUES (:prefix || nextval(:sequence::regclass), :wallet, :direction, :amount, :balance, :source, :ref, :description,
				        clock_timestamp())""")
			.param("prefix", type.prefix())
			.param("sequence", type.sequence())
			.param("wallet", wallet.id())
			.param("direction", direction)
			.param("amount", amount)
			.param("balance", wallet.balance())
			.param("source", event.source())
			.param("ref", event.reference())
			.param("description", event.description())
			.update();
	}

	private static void requirePositive(BigDecimal amount) {
		if (amount.signum() <= 0) {
			throw new IllegalArgumentException("Wallet amounts must be greater than zero");
		}
	}

}
