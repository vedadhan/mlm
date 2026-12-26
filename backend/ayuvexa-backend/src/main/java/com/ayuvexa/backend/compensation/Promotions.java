package com.ayuvexa.backend.compensation;

import java.math.BigDecimal;
import java.util.List;

import com.ayuvexa.backend.compensation.Incomes.NewIncome;
import com.ayuvexa.backend.compensation.Ranks.Rank;
import com.ayuvexa.backend.network.BinaryTree;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Awards ranks as soon as they are reached. A rank is never taken back, so only delivered orders count. */
@Component
public class Promotions {

	private final JdbcClient jdbc;
	private final Ranks ranks;
	private final Incomes incomes;

	Promotions(JdbcClient jdbc, Ranks ranks, Incomes incomes) {
		this.jdbc = jdbc;
		this.ranks = ranks;
		this.incomes = incomes;
	}

	private record Candidate(long id, String code, int rankLevel, BigDecimal selfDp, long selfBv, long leftBv, long rightBv) {

		boolean reaches(Rank rank) {
			return selfBv >= rank.selfBv() && leftBv >= rank.promoBv() && rightBv >= rank.promoBv()
					&& (rank.qualifyDp() == null || selfDp.compareTo(rank.qualifyDp()) >= 0);
		}

	}

	/** Checks the buyer and everyone above. The caller holds the tree lock, so nobody is promoted twice. */
	@Transactional(propagation = Propagation.MANDATORY)
	public void check(long buyerId) {
		List<Candidate> candidates = jdbc.sql(BinaryTree.ANCESTORS + """
				SELECT m.id, m.code, m.rank_level, m.rank_self_dp AS self_dp, m.rank_self_bv AS self_bv,
				       m.rank_left_bv AS left_bv, m.rank_right_bv AS right_bv
				FROM members m JOIN ranks r ON r.level = m.rank_level + 1
				WHERE (m.id = :member OR m.id IN (SELECT id FROM up)) AND m.rank_self_bv >= r.self_bv
				  AND m.rank_left_bv >= r.promo_bv AND m.rank_right_bv >= r.promo_bv
				  AND m.rank_self_dp >= COALESCE(r.qualify_dp, 0)""")
			.param("member", buyerId)
			.query(Candidate.class)
			.list();
		if (candidates.isEmpty()) {
			return;
		}
		List<Rank> all = ranks.all();
		for (Candidate candidate : candidates) {
			// In order, and more than one if the totals allow it
			for (Rank rank : all) {
				if (rank.level() > candidate.rankLevel()) {
					if (!candidate.reaches(rank)) {
						break;
					}
					award(candidate, rank);
				}
			}
		}
	}

	private void award(Candidate member, Rank rank) {
		jdbc.sql("UPDATE members SET rank_level = :level WHERE id = :id").param("level", rank.level())
			.param("id", member.id()).update();
		jdbc.sql("""
				INSERT INTO member_ranks (code, member_id, rank_level, achieved_at, gift)
				VALUES ('RWD' || nextval('member_rank_code_seq'), :member, :level, now(), :gift)""")
			.param("member", member.id()).param("level", rank.level()).param("gift", rank.gift()).update();
		String key = rank.level() + ":" + member.code();
		incomes.create(NewIncome.of(member.id(), "rank-award", rank.name() + " achieved: " + rank.gift(),
				BigDecimal.ZERO, "AWARD:" + key).withGift(rank.gift()));
		if (rank.growthBonus().signum() > 0) {
			incomes.create(NewIncome.of(member.id(), "growth-bonus", "One time growth bonus: " + rank.name(),
					rank.growthBonus(), "GROWTH:" + key));
		}
	}

}
