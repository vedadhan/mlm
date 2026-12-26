package com.ayuvexa.backend.mock;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.ayuvexa.backend.common.error.ApiException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

/** Trees and level reports for any sample member, put together from the list in {@code team.json}. */
class MockTeam {

	private static final int MAX_DEPTH = 5;

	private final Map<String, JsonNode> members = new LinkedHashMap<>();
	private final Map<String, String> children = new LinkedHashMap<>();

	MockTeam(JsonNode rows) {
		rows.forEach(row -> {
			members.put(row.path("id").asString(), row);
			children.put(row.path("parentId").asString("") + row.path("position").asString(), row.path("id").asString());
		});
	}

	JsonNode tree(String root, String depth) {
		int levels = depth == null || !depth.matches("\\d{1,4}") ? 3 : Math.min(Integer.parseInt(depth), MAX_DEPTH);
		return node(get(root), levels);
	}

	private JsonNode node(JsonNode member, int depth) {
		ObjectNode node = (ObjectNode) member.deepCopy();
		for (String side : List.of("left", "right")) {
			String child = children.get(member.path("id").asString() + side);
			boolean shown = child != null && depth > 0;
			node.set(side, shown ? node(members.get(child), depth - 1) : JsonNodeFactory.instance.nullNode());
			node.put(side.equals("left") ? "hasMoreLeft" : "hasMoreRight", child != null && !shown);
		}
		return node;
	}

	/** The administrator's report: {@code { member, levels }}. */
	JsonNode levels(String root) {
		JsonNode member = get(root);
		ObjectNode report = JsonNodeFactory.instance.objectNode();
		report.putObject("member").set("id", member.path("id")).set("name", member.path("name"));
		ArrayNode levels = report.putArray("levels");
		List<ObjectNode> below = below(member, null);
		for (int level = 1; !below.isEmpty(); level++) {
			long active = below.stream().filter(row -> row.path("status").asString().equals("active")).count();
			int number = level;
			below.forEach(row -> row.put("level", number));
			levels.addObject().put("level", level).put("total", below.size()).put("active", active)
				.put("inactive", below.size() - active).putArray("members").addAll(below);
			below = below.stream().flatMap(row -> below(row, row.path("leg").asString()).stream()).toList();
		}
		return report;
	}

	/** @param leg the side of the root these members are on; null right below the root */
	private List<ObjectNode> below(JsonNode parent, String leg) {
		List<ObjectNode> found = new ArrayList<>();
		for (String side : List.of("left", "right")) {
			String child = children.get(parent.path("id").asString() + side);
			if (child != null) {
				found.add(((ObjectNode) members.get(child).deepCopy()).put("leg", leg == null ? side : leg));
			}
		}
		return found;
	}

	private JsonNode get(String id) {
		JsonNode member = members.get(id.trim().toUpperCase(Locale.ROOT));
		if (member == null) {
			throw ApiException.notFound("Member not found");
		}
		return member;
	}

}
