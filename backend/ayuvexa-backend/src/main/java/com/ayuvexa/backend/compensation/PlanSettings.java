package com.ayuvexa.backend.compensation;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** The plan's rates and limits (specification section 5.12). */
@Component
public class PlanSettings {

	private final JdbcClient jdbc;

	PlanSettings(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** One consistent reading of all settings. */
	public Values load() {
		return new Values(jdbc.sql("SELECT key, value FROM plan_settings")
			.query((row, n) -> Map.entry(row.getString("key"), row.getString("value")))
			.list()
			.stream()
			.collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue)));
	}

	public record Values(Map<String, String> raw) {

		public String text(String key) {
			String value = raw.get(key);
			if (value == null) {
				throw new IllegalStateException("Missing plan setting " + key);
			}
			return value;
		}

		public BigDecimal number(String key) {
			return new BigDecimal(text(key));
		}

		/** Null means there is no limit. */
		public BigDecimal limit(String key) {
			return text(key).isBlank() ? null : number(key);
		}

		/** A list, separated by commas. */
		public List<BigDecimal> numbers(String key) {
			return Stream.of(text(key).split(",")).map(BigDecimal::new).toList();
		}

		public boolean flag(String key) {
			return Boolean.parseBoolean(text(key));
		}

	}

}
