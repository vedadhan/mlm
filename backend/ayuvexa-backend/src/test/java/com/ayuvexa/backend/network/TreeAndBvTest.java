package com.ayuvexa.backend.network;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import com.ayuvexa.backend.ApiTest;
import com.ayuvexa.backend.common.BusinessTime;
import com.ayuvexa.backend.common.DateRange;
import com.ayuvexa.backend.compensation.BvSummaries;
import com.ayuvexa.backend.network.BvLedger.Posting;
import com.ayuvexa.backend.network.BvLedger.Source;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@ApiTest
@Transactional // every test is rolled back
class TreeAndBvTest {

	@Autowired
	JdbcClient jdbc;

	@Autowired
	BinaryTree tree;

	@Autowired
	BvLedger ledger;

	@Autowired
	TeamReports reports;

	@Autowired
	BvSummaries summaries;

	@Autowired
	Clock clock;

	/** The same rules written the simplest possible way, in memory. */
	private static class Node {

		long id;
		String code;
		Node parent;
		Node left;
		Node right;
		int depth;
		int leftCount;
		int rightCount;
		long self;
		long leftBv;
		long rightBv;
		/** Delivered volume only. */
		long rankSelf;
		long rankLeft;
		long rankRight;

		Node endOf(String side) {
			Node node = this;
			while ((side.equals("LEFT") ? node.left : node.right) != null) {
				node = side.equals("LEFT") ? node.left : node.right;
			}
			return node;
		}

	}

	private int sequence;

	@Test
	void aRandomTreeMatchesASimpleModel() {
		var random = new Random(42);
		List<Node> nodes = new ArrayList<>(List.of(add(null, "LEFT")));
		for (int i = 0; i < 80; i++) {
			nodes.add(add(nodes.get(random.nextInt(nodes.size())), random.nextBoolean() ? "LEFT" : "RIGHT"));
			Node buyer = nodes.get(random.nextInt(nodes.size()));
			long bv = random.nextInt(-200, 1000);
			post(buyer.id, "R" + i, bv);
			boolean delivered = random.nextBoolean();
			if (delivered) {
				ledger.orderDelivered("R" + i);
				buyer.rankSelf += bv;
			}
			buyer.self += bv;
			for (Node child = buyer, up = buyer.parent; up != null; child = up, up = up.parent) {
				if (up.left == child) {
					up.leftBv += bv;
					up.rankLeft += delivered ? bv : 0;
				}
				else {
					up.rightBv += bv;
					up.rankRight += delivered ? bv : 0;
				}
			}
		}
		for (Node node : nodes) {
			assertThat(row(node.id)).as(node.code).isEqualTo(new Row(node.parent == null ? null : node.parent.id,
					node.depth, node.leftCount, node.rightCount, node.self, node.leftBv, node.rightBv));
			for (String period : List.of("DAY", "WEEK")) {
				assertThat(period(node.id, period)).isEqualTo(List.of(node.leftBv, node.rightBv));
			}
			assertThat(period(node.id, "MONTH")).isEqualTo(List.of(node.rankLeft, node.rankRight));
			assertThat(jdbc.sql("SELECT rank_self_bv || '/' || rank_left_bv || '/' || rank_right_bv FROM members WHERE id = :id")
				.param("id", node.id).query(String.class).single())
				.isEqualTo(node.rankSelf + "/" + node.rankLeft + "/" + node.rankRight);
		}
		Node root = nodes.get(0);
		assertThat(reports.downline(root.code, "all")).hasSize(80);
		assertThat(reports.downline(root.code, "left")).hasSize(root.leftCount)
			.allMatch(m -> m.leg().equals("left"));
		assertThat(reports.downline(root.code, "right")).hasSize(root.rightCount);
		assertThat(reports.levels(root.code, DateRange.ALL)).allSatisfy(level -> {
			assertThat(level.total()).isEqualTo(level.members().size()).isLessThanOrEqualTo(1 << level.level());
			assertThat(level.active() + level.inactive()).isEqualTo(level.total());
		}).extracting(TeamReports.Level::level).isSorted();
	}

	@Test
	void sponsorAndParentDifferAfterSpillover() {
		Node a = add(null, "LEFT");
		Node b = add(a, "LEFT");
		Node c = add(a, "LEFT");
		assertThat(c.parent).isSameAs(b);
		assertThat(reports.direct(a.code, null, DateRange.ALL)).extracting(MemberSummary::id).containsExactlyInAnyOrder(b.code, c.code);
		assertThat(reports.direct(b.code, null, DateRange.ALL)).isEmpty();
		assertThat(reports.direct(a.code, "inactive", DateRange.ALL).size() + reports.direct(a.code, "active", DateRange.ALL).size()).isEqualTo(2);
		LocalDate today = LocalDate.now(BusinessTime.ZONE);
		assertThat(reports.levels(a.code, new DateRange(today, today))).hasSize(2);
		for (DateRange other : List.of(new DateRange(today.plusDays(1), null), new DateRange(null, today.minusDays(1)))) {
			assertThat(reports.direct(a.code, null, other)).isEmpty();
			assertThat(reports.levels(a.code, other)).isEmpty();
		}
	}

	@Test
	void treeStopsAtTheRequestedDepthAndSaysSo() {
		Node a = add(null, "LEFT");
		add(a, "LEFT");
		add(a, "LEFT");
		add(a, "RIGHT");
		var node = reports.tree(a.code, 1);
		assertThat(node.hasMoreLeft()).isFalse();
		assertThat(node.left().hasMoreLeft()).isTrue();
		assertThat(node.left().left()).isNull();
		assertThat(node.right().hasMoreLeft()).isFalse();
		assertThat(reports.tree(a.code, 2).left().left()).isNotNull();
	}

	@Test
	void downlineCheckWorksInOneDirectionOnly() {
		Node a = add(null, "LEFT");
		Node b = add(a, "LEFT");
		assertThat(tree.isInDownline(a.code, b.code)).isTrue();
		assertThat(tree.isInDownline(a.code, a.code)).isTrue();
		assertThat(tree.isInDownline(b.code, a.code)).isFalse();
		assertThat(tree.isInDownline(a.code, "AYU999999")).isFalse();
	}

	@Test
	void aReversalUndoesAPosting() {
		Node a = add(null, "LEFT");
		Node b = add(a, "RIGHT");
		ledger.post(new Posting(b.id, Source.ORDER, "ORD1", 220, BigDecimal.ONE, new BigDecimal("420.50")));
		assertThat(selfDp(b.id)).isEqualByComparingTo("420.50");
		ledger.post(new Posting(b.id, Source.REVERSAL, "ORD1", -220, BigDecimal.ONE.negate(), new BigDecimal("-420.50")));
		assertThat(selfDp(b.id)).isZero();
		assertThat(row(a.id).rightBv).isZero();
		assertThat(period(a.id, "WEEK")).isEqualTo(List.of(0L, 0L));
	}

	@Test
	void theSameOrderCannotBePostedTwice() {
		Node a = add(null, "LEFT");
		post(a.id, "ORD1", 100);
		assertThatThrownBy(() -> post(a.id, "ORD1", 100)).isInstanceOf(DuplicateKeyException.class);
	}

	@Test
	@Transactional(propagation = Propagation.NEVER)
	void postingOutsideATransactionIsRefused() {
		assertThatThrownBy(() -> post(1, "ORD1", 100)).isInstanceOf(IllegalTransactionStateException.class);
	}

	@Test
	void bvSummaryAddsCarryForwardToTheOpenPeriod() {
		Node a = add(null, "LEFT");
		Node left = add(a, "LEFT");
		Node right = add(a, "RIGHT");
		post(left.id, "O1", 250);
		post(right.id, "O2", 100);
		jdbc.sql("UPDATE members SET carry_forward_right_bv = 600, status = 'ACTIVE' WHERE id = :id").param("id", a.id).update();
		var summary = summaries.of(a.code, true);
		var period = summary.currentPeriod();
		assertThat(period.frequency()).isEqualTo("weekly");
		assertThat(period.from()).isEqualTo(BusinessTime.weekStart(BusinessTime.today(clock)));
		assertThat(period.to()).isEqualTo(period.from().plusDays(6));
		assertThat(period.matchableBv()).isEqualTo(250);
		assertThat(period.estimatedBonus()).isEqualByComparingTo("250");
		assertThat(summaries.of(a.code, false).currentPeriod().estimatedBonus()).isNull();

		jdbc.sql("UPDATE plan_settings SET value = 'DAILY' WHERE key = 'matching.frequency'").update();
		assertThat(summaries.of(a.code, true).currentPeriod().frequency()).as("until next Monday").isEqualTo("weekly");
		jdbc.sql("UPDATE setting_history SET starts_on = starts_on - 7 WHERE value = 'DAILY'").update();
		jdbc.sql("UPDATE plan_settings SET value = '80' WHERE key = 'matching.daily_cap'").update();
		assertThat(summaries.of(a.code, true).currentPeriod().estimatedBonus()).isEqualByComparingTo("80");
		jdbc.sql("UPDATE members SET status = 'INACTIVE' WHERE id = :id").param("id", a.id).update();
		assertThat(summaries.of(a.code, true).currentPeriod().estimatedBonus()).isZero();
	}

	/** Spillover makes long chains, so posting and placing must stay quick in a deep tree. */
	@Test
	void aChainOfFiveThousandStaysUsable() {
		Node top = add(null, "LEFT");
		jdbc.sql("""
				WITH RECURSIVE base AS (SELECT COALESCE(MAX(id), 0) AS id FROM members)
				INSERT INTO members (id, code, name, email, mobile, parent_id, position, depth, joined_at)
				OVERRIDING SYSTEM VALUE
				SELECT base.id + n, 'D' || n, 'Deep', 'd' || n || '@x.in', '8' || lpad(n::text, 9, '0'),
				       CASE WHEN n = 1 THEN :top ELSE base.id + n - 1 END, 'LEFT', n, now()
				FROM base, generate_series(1, 5000) AS n""").param("top", top.id).update();
		// Uncommitted bulk rows mislead the automatic statistics. Real members arrive one by one.
		jdbc.sql("ANALYZE members").update();
		long last = jdbc.sql("SELECT id FROM members WHERE code = 'D5000'").query(Long.class).single();
		long start = System.nanoTime();
		post(last, "DEEP", 10);
		assertThat(tree.findSlot(top.id, "LEFT").parentId()).isEqualTo(last);
		assertThat(tree.isInDownline(top.code, "D5000")).isTrue();
		long millis = (System.nanoTime() - start) / 1_000_000;
		System.out.println("Deep chain of 5000: " + millis + " ms");
		assertThat(row(top.id).leftBv).isEqualTo(10);
		assertThat(millis).isLessThan(10_000);
	}

	private Node add(Node sponsor, String side) {
		tree.lock();
		var slot = tree.findSlot(sponsor == null ? null : sponsor.id, side);
		int n = ++sequence;
		Node node = new Node();
		node.code = "TREE" + n;
		node.id = jdbc.sql("""
				INSERT INTO members (code, name, email, mobile, sponsor_id, parent_id, position, depth, joined_at)
				VALUES (:code, 'Tree', :email, :mobile, :sponsor, :parent, :side, :depth, now()) RETURNING id""")
			.param("code", node.code)
			.param("email", node.code.toLowerCase() + "@x.in")
			.param("mobile", "7%09d".formatted(n))
			.param("sponsor", sponsor == null ? null : sponsor.id)
			.param("parent", slot.parentId())
			.param("side", side)
			.param("depth", slot.depth())
			.query(Long.class)
			.single();
		tree.countNewMember(node.id);
		if (sponsor != null) {
			node.parent = sponsor.endOf(side);
			node.depth = node.parent.depth + 1;
			if (side.equals("LEFT")) {
				node.parent.left = node;
			}
			else {
				node.parent.right = node;
			}
			for (Node child = node, up = node.parent; up != null; child = up, up = up.parent) {
				if (up.left == child) {
					up.leftCount++;
				}
				else {
					up.rightCount++;
				}
			}
		}
		return node;
	}

	private void post(long member, String reference, long bv) {
		ledger.post(new Posting(member, Source.ORDER, reference, bv, BigDecimal.ZERO, BigDecimal.ZERO));
	}

	record Row(Long parentId, int depth, int leftCount, int rightCount, long selfBv, long leftBv, long rightBv) {
	}

	private Row row(long id) {
		return jdbc.sql("SELECT parent_id, depth, left_count, right_count, self_bv, left_bv, right_bv FROM members WHERE id = :id")
			.param("id", id).query(Row.class).single();
	}

	private BigDecimal selfDp(long id) {
		return jdbc.sql("SELECT self_dp FROM members WHERE id = :id").param("id", id).query(BigDecimal.class).single();
	}

	private List<Long> period(long id, String type) {
		return jdbc.sql("SELECT left_bv, right_bv FROM member_period_bv WHERE member_id = :id AND period_type = :type")
			.param("id", id).param("type", type)
			.query((row, n) -> List.of(row.getLong(1), row.getLong(2))).optional().orElse(List.of(0L, 0L));
	}

}
