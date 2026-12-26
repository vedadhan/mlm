package com.ayuvexa.backend.network;

import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** The placement tree. Every change to it, and to the BV totals in it, happens under one database lock. */
@Component
public class BinaryTree {

	/** Any fixed number works, as long as nothing else uses it. */
	private static final long LOCK = 7_001;

	/** Everyone above a member, each with the leg ('LEFT' or 'RIGHT') the member is in. */
	public static final String ANCESTORS = """
			WITH RECURSIVE up AS (
			  SELECT parent_id AS id, position AS leg FROM members WHERE id = :member AND parent_id IS NOT NULL
			  UNION ALL
			  SELECT p.parent_id, p.position FROM up JOIN members p ON p.id = up.id WHERE p.parent_id IS NOT NULL
			)
			""";

	private final JdbcClient jdbc;

	BinaryTree(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** @param parentId null at the top of a tree */
	public record Slot(Long parentId, int depth) {
	}

	/** Waits for other placements and BV postings; released when the transaction ends. */
	@Transactional(propagation = Propagation.MANDATORY)
	public void lock() {
		jdbc.sql("SELECT pg_advisory_xact_lock(:key)").param("key", LOCK).query((row, n) -> 1).single();
	}

	/**
	 * Finds the place for a new member: the end of the chosen leg below the sponsor, always following the same
	 * side. Call {@link #lock()} first, so that nobody else takes the place.
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public Slot findSlot(Long sponsorId, String side) {
		if (sponsorId == null) {
			return new Slot(null, 0);
		}
		return jdbc.sql("""
				WITH RECURSIVE leg AS (
				  SELECT id, depth, 0 AS steps FROM members WHERE id = :sponsor
				  UNION ALL
				  SELECT c.id, c.depth, leg.steps + 1
				  FROM leg JOIN members c ON c.parent_id = leg.id AND c.position = :side
				)
				SELECT id, depth FROM leg ORDER BY steps DESC LIMIT 1
				""")
			.param("sponsor", sponsorId)
			.param("side", side)
			.query((row, n) -> new Slot(row.getLong("id"), row.getInt("depth") + 1))
			.single();
	}

	/** Adds a newly placed member to the left or right count of everyone above. */
	@Transactional(propagation = Propagation.MANDATORY)
	public void countNewMember(long memberId) {
		jdbc.sql(ANCESTORS + """
				UPDATE members m
				   SET left_count  = m.left_count  + CASE WHEN up.leg = 'LEFT'  THEN 1 ELSE 0 END,
				       right_count = m.right_count + CASE WHEN up.leg = 'RIGHT' THEN 1 ELSE 0 END
				  FROM up WHERE m.id = up.id
				""").param("member", memberId).update();
	}

	/** True if {@code memberCode} is {@code ancestorCode} or anywhere below. */
	public boolean isInDownline(String ancestorCode, String memberCode) {
		Optional<Integer> found = jdbc.sql("""
				WITH RECURSIVE up AS (
				  SELECT id, parent_id, code FROM members WHERE code = :member
				  UNION ALL
				  SELECT p.id, p.parent_id, p.code FROM up JOIN members p ON p.id = up.parent_id
				)
				SELECT 1 FROM up WHERE code = :ancestor
				""").param("member", memberCode).param("ancestor", ancestorCode).query(Integer.class).optional();
		return found.isPresent();
	}

}
