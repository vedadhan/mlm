package com.ayuvexa.backend.mock;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.ayuvexa.backend.common.BusinessTime;
import com.ayuvexa.backend.common.DateRange;
import com.ayuvexa.backend.common.error.ApiException;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

/**
 * Finds the sample reply for a request. Lists are filtered, single rows are looked up, and the reply to a change
 * repeats what was sent. Nothing is remembered: the next request sees the original data again.
 */
class MockData {

	/** Not names of fields to filter by. */
	private static final Set<String> SPECIAL = Set.of("page", "size", "from", "to", "q", "blocked", "bestSeller", "depth");

	private static final List<String> SEARCHED = List.of("name", "id", "email", "mobile");

	private final Map<String, Route> routes;
	private final Map<String, JsonNode> files = new HashMap<>();
	private final MockTeam team;

	MockData(JsonMapper json) {
		this.routes = read("routes", in -> json.readValue(in, new TypeReference<Map<String, Route>>() {
		}));
		routes.values().forEach(route -> {
			load(json, route.data());
			if (route.choose() != null) {
				route.choose().values().forEach(file -> load(json, file));
			}
		});
		load(json, "team");
		this.team = new MockTeam(files.get("team"));
	}

	record Call(String method, Map<String, String> path, Map<String, String> query, JsonNode body) {
	}

	private interface Reader<T> {

		T read(InputStream in) throws IOException;

	}

	private static <T> T read(String name, Reader<T> reader) {
		try (InputStream in = new ClassPathResource("mock/" + name + ".json").getInputStream()) {
			return reader.read(in);
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

	private void load(JsonMapper json, String name) {
		if (name != null) {
			files.computeIfAbsent(name, file -> read("data/" + file, json::readTree));
		}
	}

	Map<String, Route> routes() {
		return routes;
	}

	/** @param endpoint for example {@code GET /products/{productId}} */
	Route route(String endpoint) {
		return routes.get(endpoint);
	}

	/** Always a copy, so that no request can change the samples. */
	JsonNode reply(Route route, Call call) {
		if (route.tree() != null) {
			String member = call.path().get(route.id());
			if (route.tree().equals("tree")) {
				return team.tree(member, call.query().get("depth"));
			}
			return route.part() == null ? team.levels(member) : team.levels(member).path(route.part());
		}
		String file = route.data();
		if (route.choose() != null) {
			file = route.choose().getOrDefault(call.body().path("paymentMethod").asString(""), file);
		}
		JsonNode data = files.get(file).deepCopy();
		if (route.part() != null) {
			data = data.path(filled(route.part(), call));
			if (data.isMissingNode()) {
				throw ApiException.notFound("Not found in the mock data");
			}
		}
		if (!(data instanceof ArrayNode rows)) {
			return change(data, route, call);
		}
		if (route.id() != null) {
			return change(find(rows, route.keyField(), call.path().get(route.id())), route, call);
		}
		// The first row stands for a new record
		return call.method().equals("GET") || Boolean.TRUE.equals(route.list()) ? filter(rows, route, call.query()) : change(rows.get(0), route, call);
	}

	private static JsonNode find(ArrayNode rows, String key, String value) {
		return rows.valueStream().filter(row -> row.path(key).asString().equalsIgnoreCase(value)).findFirst()
			.orElseThrow(() -> ApiException.notFound(value + " is not in the mock data"));
	}

	// ---------- reading ----------

	private static ArrayNode filter(ArrayNode rows, Route route, Map<String, String> query) {
		var period = new DateRange(day(query.get("from")), day(query.get("to")));
		List<JsonNode> matching = rows.valueStream().filter(row -> matches(row, route, query, period)).toList();
		return JsonNodeFactory.instance.arrayNode().addAll(matching);
	}

	private static boolean matches(JsonNode row, Route route, Map<String, String> query, DateRange period) {
		if (route.date() != null && !row.path(route.date()).isNull() && !period.includes(moment(row.path(route.date()).asString()))) {
			return false;
		}
		String text = query.getOrDefault("q", "").trim().toLowerCase(Locale.ROOT);
		if (SEARCHED.stream().noneMatch(field -> row.path(field).asString("").toLowerCase(Locale.ROOT).contains(text))) {
			return false;
		}
		if (Boolean.parseBoolean(query.get("bestSeller")) && !row.path("bestSeller").asBoolean()) {
			return false;
		}
		String blocked = query.getOrDefault("blocked", "");
		if (!blocked.isBlank() && !row.at("/restrictions/login").asString("").equals(blocked)) {
			return false;
		}
		return query.entrySet().stream().filter(filter -> !SPECIAL.contains(filter.getKey()))
			.allMatch(filter -> equal(row.path(route.renamed(filter.getKey())), filter.getValue()));
	}

	/** Blank and "all" do not filter, and neither does a name the rows do not have. */
	private static boolean equal(JsonNode field, String wanted) {
		return wanted.isBlank() || wanted.equals("all") || field.isMissingNode() || field.asString("").equalsIgnoreCase(wanted.trim());
	}

	private static LocalDate day(String text) {
		try {
			return text == null || text.isBlank() ? null : LocalDate.parse(text);
		}
		catch (DateTimeParseException ex) {
			throw ApiException.invalid("Dates must look like 2026-12-31");
		}
	}

	private static Instant moment(String text) {
		return text.length() == 10 ? BusinessTime.startOf(LocalDate.parse(text)) : Instant.parse(text);
	}

	// ---------- changing ----------

	private JsonNode change(JsonNode reply, Route route, Call call) {
		if (!(reply instanceof ObjectNode row)) {
			return reply;
		}
		if (!Boolean.FALSE.equals(route.echo())) {
			copy(call.body(), route.into() == null ? row : (ObjectNode) row.path(route.into()), route);
		}
		if (route.toggle() != null) {
			row.put(route.toggle(), !row.path(route.toggle()).asBoolean());
		}
		if (route.set() != null) {
			route.set().forEach((field, value) -> row.putPOJO(field, value instanceof String text ? filled(text, call) : value));
		}
		return row;
	}

	/** Takes over what the reply has too, in the reply's own type. Forms send numbers as text, and blanks for "not entered". */
	private static void copy(JsonNode from, ObjectNode to, Route route) {
		from.properties().forEach(sent -> {
			String name = route.renamed(sent.getKey());
			JsonNode value = sent.getValue();
			JsonNode sample = to.path(name);
			if (sample.isMissingNode() || value.isNull() || value.isString() && value.asString().isBlank()) {
				return;
			}
			if (value.isObject() && sample instanceof ObjectNode inner) {
				copy(value, inner, route);
			}
			else if (sample.isNumber() && value.isString()) {
				value.asDecimalOpt().ifPresent(number -> to.put(name, number));
			}
			else if (value.isValueNode() && (sample.isNull() || sample.getNodeType() == value.getNodeType())) {
				to.set(name, value);
			}
		});
	}

	/** Puts the path variables into a text such as {@code {memberId}}. */
	private static String filled(String text, Call call) {
		String result = text;
		for (var variable : call.path().entrySet()) {
			result = result.replace("{" + variable.getKey() + "}", variable.getValue());
		}
		return result;
	}

}
