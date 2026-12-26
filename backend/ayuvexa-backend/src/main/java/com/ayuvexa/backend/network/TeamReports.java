package com.ayuvexa.backend.network;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import com.ayuvexa.backend.common.DateRange;
import com.ayuvexa.backend.common.Json;
import com.ayuvexa.backend.common.error.ApiException;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Read-only views of the placement tree. */
@Component
public class TeamReports {

	private static final int MAX_DEPTH = 5;

	private final JdbcClient jdbc;

	TeamReports(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	public record TreeNode(@JsonUnwrapped MemberSummary member, TreeNode left, TreeNode right, boolean hasMoreLeft,
			boolean hasMoreRight) {
	}

	/** @param level counted from the member being viewed */
	public record DownlineMember(@JsonUnwrapped MemberSummary member, int level, String leg) {
	}

	public record Level(int level, int total, int active, int inactive, List<DownlineMember> members) {
	}

	public record Root(String id, String name, int size) {
	}

	/** @param depth levels below the root, limited to 5 */
	public TreeNode tree(String rootCode, int depth) {
		int levels = Math.max(0, Math.min(depth, MAX_DEPTH));
		Map<String, MemberSummary> byPlace = new HashMap<>();
		MemberSummary[] root = new MemberSummary[1];
		jdbc.sql("""
				WITH RECURSIVE tree AS (
				  SELECT id, 0 AS level FROM members WHERE code = :root
				  UNION ALL
				  SELECT c.id, tree.level + 1 FROM tree JOIN members c ON c.parent_id = tree.id WHERE tree.level < :depth
				)
				SELECT tree.level, %s FROM tree JOIN members m ON m.id = tree.id %s
				""".formatted(MemberSummary.COLUMNS, MemberSummary.JOINS))
			.param("root", rootCode)
			.param("depth", levels)
			.query(row -> {
				MemberSummary member = MemberSummary.from(row, 0);
				if (row.getInt("level") == 0) {
					root[0] = member;
				}
				else {
					byPlace.put(member.parentId() + member.position(), member);
				}
			});
		if (root[0] == null) {
			throw ApiException.notFound("Member not found");
		}
		return node(root[0], levels, byPlace);
	}

	private static TreeNode node(MemberSummary member, int depth, Map<String, MemberSummary> byPlace) {
		if (member == null) {
			return null;
		}
		if (depth == 0) {
			return new TreeNode(member, null, null, member.leftCount() > 0, member.rightCount() > 0);
		}
		return new TreeNode(member, node(byPlace.get(member.id() + "left"), depth - 1, byPlace),
				node(byPlace.get(member.id() + "right"), depth - 1, byPlace), false, false);
	}

	/** @param side {@code all}, {@code left} or {@code right} */
	public List<DownlineMember> downline(String rootCode, String side) {
		if (!List.of("all", "left", "right").contains(side)) {
			throw ApiException.invalid("Side must be all, left or right");
		}
		return jdbc.sql("""
				WITH RECURSIVE down AS (
				  SELECT c.id, 1 AS level, c.position AS leg
				  FROM members c JOIN members root ON root.id = c.parent_id
				  WHERE root.code = :root AND (:side = 'ALL' OR c.position = :side)
				  UNION ALL
				  SELECT c.id, down.level + 1, down.leg FROM down JOIN members c ON c.parent_id = down.id
				)
				SELECT down.level, down.leg, %s FROM down JOIN members m ON m.id = down.id %s
				ORDER BY down.level, m.id
				""".formatted(MemberSummary.COLUMNS, MemberSummary.JOINS))
			.param("root", rootCode)
			.param("side", side.toUpperCase(Locale.ROOT))
			.query((row, n) -> new DownlineMember(MemberSummary.from(row, n), row.getInt("level"),
					row.getString("leg").toLowerCase(Locale.ROOT)))
			.list();
	}

	/** @param joined only members who joined in this period */
	public List<Level> levels(String rootCode, DateRange joined) {
		Map<Integer, List<DownlineMember>> byLevel = new TreeMap<>();
		downline(rootCode, "all").stream().filter(m -> joined.includes(m.member().joinedAt())).forEach(m -> byLevel.computeIfAbsent(m.level(), level -> new ArrayList<>()).add(m));
		return byLevel.entrySet().stream().map(entry -> {
			var members = entry.getValue();
			int active = (int) members.stream().filter(m -> m.member().status().equals("active")).count();
			return new Level(entry.getKey(), members.size(), active, members.size() - active, members);
		}).toList();
	}

	/**
	 * Everyone the member sponsored, wherever they are placed.
	 * @param status active or inactive; null for both
	 */
	public List<MemberSummary> direct(String sponsorCode, String status, DateRange joined) {
		return jdbc.sql("""
				SELECT %s FROM members m %s
				WHERE sponsor.code = :sponsor AND (:status = '' OR lower(m.status) = :status) %s
				ORDER BY m.joined_at DESC, m.id DESC
				""".formatted(MemberSummary.COLUMNS, MemberSummary.JOINS, DateRange.sql("m.joined_at")))
			.param("sponsor", sponsorCode)
			.param("status", Json.blankIfNull(status))
			.param("from", joined.from())
			.param("to", joined.to())
			.query(MemberSummary::from)
			.list();
	}

	/** The tops of all trees, largest first. */
	public List<Root> roots() {
		return jdbc.sql("""
				SELECT code AS id, name, 1 + left_count + right_count AS size FROM members
				WHERE parent_id IS NULL ORDER BY size DESC, members.id""").query(Root.class).list();
	}

}
