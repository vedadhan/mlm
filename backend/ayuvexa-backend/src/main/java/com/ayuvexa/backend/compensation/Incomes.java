package com.ayuvexa.backend.compensation;

import java.math.BigDecimal;
import java.util.List;
import java.util.function.Function;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The only place that creates income. Deductions are taken here, and every income starts unpaid: the money
 * reaches the wallet when an administrator releases the payouts.
 */
@Component
public class Incomes {

	/**
	 * @param sourceKey names the event being paid for; a second income with the same key is ignored
	 * @param matchedBv matching bonuses only
	 * @param fromMemberId bonuses on one sale only: the buyer, with the BV the bonus was based on
	 * @param gift rank awards only
	 */
	public record NewIncome(long memberId, String type, String description, BigDecimal gross, String sourceKey,
			Long matchedBv, Long fromMemberId, Long baseBv, String gift) {

		static NewIncome of(long memberId, String type, String description, BigDecimal gross, String sourceKey) {
			return new NewIncome(memberId, type, description, gross, sourceKey, null, null, null, null);
		}

		NewIncome withGross(BigDecimal amount) {
			return new NewIncome(memberId, type, description, amount, sourceKey, matchedBv, fromMemberId, baseBv, gift);
		}

		NewIncome matched(long bv) {
			return new NewIncome(memberId, type, description, gross, sourceKey, bv, fromMemberId, baseBv, gift);
		}

		NewIncome from(long buyerId, long bv) {
			return new NewIncome(memberId, type, description, gross, sourceKey, matchedBv, buyerId, bv, gift);
		}

		NewIncome withGift(String name) {
			return new NewIncome(memberId, type, description, gross, sourceKey, matchedBv, fromMemberId, baseBv, name);
		}

	}

	private final JdbcClient jdbc;
	private final PlanSettings settings;

	Incomes(JdbcClient jdbc, PlanSettings settings) {
		this.jdbc = jdbc;
		this.settings = settings;
	}

	@Transactional(propagation = Propagation.MANDATORY)
	public void create(NewIncome... incomes) {
		create(List.of(incomes));
	}

	/** PostgreSQL's round() takes halves away from zero, which for these amounts is the same as half-up. */
	@Transactional(propagation = Propagation.MANDATORY)
	public void create(List<NewIncome> incomes) {
		if (incomes.isEmpty()) {
			return;
		}
		var plan = settings.load();
		jdbc.sql("""
				INSERT INTO incomes (code, member_id, type, description, income_date, gross, tds, admin_charge, net,
				                     matched_bv, source_member_id, base_bv, gift, source_key)
				SELECT 'INC' || nextval('income_code_seq'), m.id, i.type, i.description, now(), i.gross, d.tds, d.admin,
				       i.gross - d.tds - d.admin, i.matched, i.source, i.base, i.gift, i.key
				FROM unnest(:members::bigint[], :types::varchar[], :descriptions::varchar[], :gross::numeric[], :matched::bigint[],
				            :sources::bigint[], :bases::bigint[], :gifts::varchar[], :keys::varchar[])
				  AS i(member, type, description, gross, matched, source, base, gift, key)
				JOIN members m ON m.id = i.member
				CROSS JOIN LATERAL (
				  SELECT round(i.gross * :adminRate) AS admin,
				         round(i.gross * CASE WHEN m.pan_encrypted IS NULL THEN :noPanRate ELSE :tdsRate END) AS tds) d
				ON CONFLICT (source_key) DO NOTHING""")
			.param("members", longs(incomes, NewIncome::memberId))
			.param("types", texts(incomes, NewIncome::type))
			.param("descriptions", texts(incomes, NewIncome::description))
			.param("gross", texts(incomes, income -> income.gross().toPlainString()))
			.param("matched", longs(incomes, NewIncome::matchedBv))
			.param("sources", longs(incomes, NewIncome::fromMemberId))
			.param("bases", longs(incomes, NewIncome::baseBv))
			.param("gifts", texts(incomes, NewIncome::gift))
			.param("keys", texts(incomes, NewIncome::sourceKey))
			.param("tdsRate", plan.number("income.tds_rate"))
			.param("noPanRate", plan.number("income.tds_rate_no_pan"))
			.param("adminRate", plan.number("income.admin_rate"))
			.update();
	}

	/** One array per column: PostgreSQL then writes thousands of rows in a single statement. */
	static <T> Long[] longs(List<T> rows, Function<T, Long> column) {
		return rows.stream().map(column).toArray(Long[]::new);
	}

	static <T> String[] texts(List<T> rows, Function<T, String> column) {
		return rows.stream().map(column).toArray(String[]::new);
	}

}
