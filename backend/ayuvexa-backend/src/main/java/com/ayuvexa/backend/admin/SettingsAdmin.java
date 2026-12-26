package com.ayuvexa.backend.admin;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.ayuvexa.backend.auth.CurrentUser;
import com.ayuvexa.backend.common.AuditLog;
import com.ayuvexa.backend.common.error.ApiException;
import com.ayuvexa.backend.compensation.PlanSettings;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reads and changes the plan's rates. Every value is checked, because a typing mistake here would pay real money. */
@Service
class SettingsAdmin {

	/** @param read from the stored text to JSON; @param check from JSON to the stored text */
	private record Setting(Function<String, Object> read, Function<Object, String> check) {
	}

	private static final Map<String, Setting> SETTINGS = new LinkedHashMap<>();

	static {
		SETTINGS.put("plan.confirmed", flag());
		SETTINGS.put("matching.percent", number("0", "100", 2));
		SETTINGS.put("matching.frequency", choice("WEEKLY", "DAILY"));
		SETTINGS.put("matching.daily_cap", limit("1000000000", 0));
		SETTINGS.put("matching.weekly_cap", limit("1000000000", 0));
		SETTINGS.put("matching.company_cap_pct", limit("100", 2));
		SETTINGS.put("direct.percent", number("0", "100", 2));
		SETTINGS.put("direct.on_activation", flag());
		SETTINGS.put("payout.limit_pct", limit("100", 2));
		SETTINGS.put("leadership.percent", number("0", "100", 2));
		SETTINGS.put("repurchase.level_pct", number("0", "100", 2));
		SETTINGS.put("repurchase.levels", number("1", "20", 0));
		SETTINGS.put("buyback.first_pct", number("0", "100", 2));
		SETTINGS.put("buyback.next_pct", number("0", "100", 2));
		SETTINGS.put("level.enabled", flag());
		SETTINGS.put("level.percents", percents());
		SETTINGS.put("pool.enabled", flag());
		SETTINGS.put("pool.percent", number("0", "1000", 2));
		SETTINGS.put("pool.cap_multiple", number("0", "1000", 2));
		SETTINGS.put("royalty.enabled", flag());
		SETTINGS.put("royalty.star_directs", number("1", "1000", 0));
		SETTINGS.put("royalty.star_percent", number("0", "100", 2));
		SETTINGS.put("royalty.crown_directs", number("1", "1000", 0));
		SETTINGS.put("royalty.crown_percent", number("0", "100", 2));
		SETTINGS.put("shopping.max_order_pct", number("0", "90", 2));
		SETTINGS.put("shopping.income_share_pct", number("0", "100", 2));
		SETTINGS.put("income.tds_rate", number("0", "0.5", 4));
		SETTINGS.put("income.tds_rate_no_pan", number("0", "0.5", 4));
		SETTINGS.put("income.admin_rate", number("0", "0.5", 4));
		SETTINGS.put("withdrawal.min", number("1", "1000000", 2));
		SETTINGS.put("withdrawal.charge_rate", number("0", "0.5", 4));
		SETTINGS.put("withdrawal.kyc_policy", choice("ALL", "ANY"));
		SETTINGS.put("activation.min_order_dp", number("0", "1000000", 2));
		SETTINGS.put("order.payment_timeout_minutes", number("5", "1440", 0));
		SETTINGS.put("fund_request.min", number("1", "1000000", 2));
	}

	private final JdbcClient jdbc;
	private final PlanSettings settings;
	private final AuditLog audit;

	SettingsAdmin(JdbcClient jdbc, PlanSettings settings, AuditLog audit) {
		this.jdbc = jdbc;
		this.settings = settings;
		this.audit = audit;
	}

	Map<String, Object> all() {
		var stored = settings.load();
		Map<String, Object> result = new LinkedHashMap<>();
		SETTINGS.forEach((key, setting) -> result.put(key, setting.read().apply(stored.text(key))));
		return result;
	}

	/**
	 * Changes the given keys, all or none. Values that stay the same are left alone: changing
	 * {@code plan.confirmed} or the frequency also records from which day it counts.
	 */
	@Transactional
	Map<String, Object> change(CurrentUser admin, Map<String, Object> changes) {
		if (changes.isEmpty()) {
			throw ApiException.invalid("Nothing to change");
		}
		jdbc.sql("SELECT key FROM plan_settings ORDER BY key FOR UPDATE").query(String.class).list();
		Map<String, Object> old = all();
		Map<String, Object> before = new LinkedHashMap<>();
		Map<String, Object> after = new LinkedHashMap<>();
		changes.forEach((key, value) -> {
			Setting setting = SETTINGS.get(key);
			if (setting == null) {
				throw ApiException.invalid("Unknown setting " + key);
			}
			String text;
			try {
				text = setting.check().apply(value);
			}
			catch (IllegalArgumentException ex) {
				throw ApiException.invalid(key + ": " + ex.getMessage());
			}
			if (!same(old.get(key), setting.read().apply(text))) {
				jdbc.sql("UPDATE plan_settings SET value = :value, updated_by = :admin WHERE key = :key")
					.param("value", text).param("admin", admin.userId()).param("key", key).update();
				before.put(key, old.get(key));
				after.put(key, setting.read().apply(text));
			}
		});
		requireConsistent();
		if (!after.isEmpty()) {
			audit.record(admin, "settings.update", "settings", "plan", before, after);
		}
		return all();
	}

	/** Checked on the result, so that several values can be changed together. */
	private void requireConsistent() {
		var plan = settings.load();
		boolean costly = Stream.of("level.enabled", "pool.enabled", "royalty.enabled").anyMatch(plan::flag);
		if (costly && plan.limit("payout.limit_pct") == null) {
			throw ApiException.invalid("Set payout.limit_pct before switching on the level, pool or royalty bonus");
		}
		if (plan.number("royalty.crown_directs").compareTo(plan.number("royalty.star_directs")) <= 0) {
			throw ApiException.invalid("royalty.crown_directs must be more than royalty.star_directs");
		}
	}

	private static boolean same(Object a, Object b) {
		return a instanceof BigDecimal x && b instanceof BigDecimal y ? x.compareTo(y) == 0 : Objects.equals(a, b);
	}

	private static Setting flag() {
		return new Setting(Boolean::valueOf, value -> {
			if (value instanceof Boolean) {
				return value.toString();
			}
			throw new IllegalArgumentException("must be true or false");
		});
	}

	/** One percentage of the PV per level, starting with level 2. */
	private static Setting percents() {
		Setting percent = number("0", "1000", 2);
		return new Setting(text -> Stream.of(text.split(",")).map(BigDecimal::new).toList(), value -> {
			if (value instanceof List<?> list && !list.isEmpty() && list.size() <= 20) {
				return list.stream().map(percent.check()).collect(Collectors.joining(","));
			}
			throw new IllegalArgumentException("must be a list of 1 to 20 percentages");
		});
	}

	private static Setting choice(String... options) {
		return new Setting(text -> text, value -> {
			if (value instanceof String && List.of(options).contains(value)) {
				return (String) value;
			}
			throw new IllegalArgumentException("must be " + String.join(" or ", options));
		});
	}

	/** Null, stored as an empty text, means there is no limit. */
	private static Setting limit(String max, int decimals) {
		Setting number = number("0", max, decimals);
		return new Setting(text -> text.isBlank() ? null : new BigDecimal(text),
				value -> value == null ? "" : number.check().apply(value));
	}

	private static Setting number(String min, String max, int decimals) {
		return new Setting(BigDecimal::new, value -> {
			if (value instanceof Number) {
				BigDecimal number = new BigDecimal(value.toString());
				if (number.compareTo(new BigDecimal(min)) >= 0 && number.compareTo(new BigDecimal(max)) <= 0
						&& number.stripTrailingZeros().scale() <= decimals) {
					return number.toPlainString();
				}
			}
			throw new IllegalArgumentException("must be a number from " + min + " to " + max
					+ (decimals == 0 ? ", without decimals" : ", with at most " + decimals + " decimals"));
		});
	}

}
