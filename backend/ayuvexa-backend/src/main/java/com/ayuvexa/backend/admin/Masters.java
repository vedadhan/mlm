package com.ayuvexa.backend.admin;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import com.ayuvexa.backend.auth.CurrentUser;
import com.ayuvexa.backend.common.AuditLog;
import com.ayuvexa.backend.common.Json;
import com.ayuvexa.backend.common.error.ApiException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The company's bank accounts and the lists of countries, states and cities. Nothing is ever deleted: a record
 * is switched off, because members and payments may refer to it.
 */
@Service
class Masters {

	private static final Pattern IFSC = Pattern.compile("[A-Z]{4}0[A-Z0-9]{6}");
	private static final Pattern ACCOUNT = Pattern.compile("\\d{9,18}");
	private static final Pattern DIAL_CODE = Pattern.compile("(\\+\\d{1,4})?");

	private final JdbcClient jdbc;
	private final AuditLog audit;

	Masters(JdbcClient jdbc, AuditLog audit) {
		this.jdbc = jdbc;
		this.audit = audit;
	}

	enum Kind {

		BANKS("company_banks", "'BNK' || nextval('bank_code_seq')", """
				SELECT code AS id, bank_name, account_name, account_number, ifsc, COALESCE(branch, '') AS branch,
				       COALESCE(upi, '') AS upi, active FROM company_banks""", "code", Bank.class),
		COUNTRIES("countries", "'CN' || nextval('country_code_seq')",
				"SELECT code AS id, name, COALESCE(dial_code, '') AS code, active FROM countries", "name", Country.class),
		STATES("states", "'ST' || nextval('state_code_seq')",
				"SELECT code AS id, name, country_code AS country_id, active FROM states", "name", State.class),
		CITIES("cities", "'CT' || nextval('city_code_seq')",
				"SELECT code AS id, name, state_code AS state_id, active FROM cities", "name", City.class);

		final String table;
		final String newCode;
		final String select;
		final String order;
		final Class<? extends Record> type;

		Kind(String table, String newCode, String select, String order, Class<? extends Record> type) {
			this.table = table;
			this.newCode = newCode;
			this.select = select;
			this.order = order;
			this.type = type;
		}

		static Kind parse(String text) {
			for (Kind kind : values()) {
				if (kind.name().equalsIgnoreCase(text)) {
					return kind;
				}
			}
			throw ApiException.notFound("Unknown master");
		}

	}

	record Bank(String id, String bankName, String accountName, String accountNumber, String ifsc, String branch,
			String upi, boolean active) {
	}

	/** @param code the dialling code, for example +91 */
	record Country(String id, String name, String code, boolean active) {
	}

	record State(String id, String name, String countryId, boolean active) {
	}

	record City(String id, String name, String stateId, boolean active) {
	}

	/** The fields of all four kinds; each uses its own. */
	record Input(String name, String code, String countryId, String stateId, String bankName, String accountName,
			String accountNumber, String ifsc, String branch, String upi) {
	}

	record All(List<? extends Record> countries, List<? extends Record> states, List<? extends Record> cities,
			List<? extends Record> banks) {
	}

	All all() {
		return new All(list(Kind.COUNTRIES), list(Kind.STATES), list(Kind.CITIES), list(Kind.BANKS));
	}

	record Locations(List<Country> countries, List<State> states, List<City> cities) {
	}

	/** What visitors can choose from. Switching off a country or state also hides what is in it. */
	Locations locations() {
		return new Locations(
				jdbc.sql(Kind.COUNTRIES.select + " WHERE active ORDER BY name").query(Country.class).list(),
				jdbc.sql(Kind.STATES.select + """
						 WHERE active AND country_code IN (SELECT code FROM countries WHERE active) ORDER BY name""".indent(1))
					.query(State.class).list(),
				jdbc.sql(Kind.CITIES.select + """
						 WHERE active AND state_code IN (
						  SELECT s.code FROM states s JOIN countries c ON c.code = s.country_code WHERE s.active AND c.active)
						ORDER BY name""".indent(1)).query(City.class).list());
	}

	/** @param id null to create a record */
	@Transactional
	Record save(CurrentUser admin, Kind kind, String id, Input input) {
		Record before = id == null ? null : find(kind, id);
		String saved;
		try {
			saved = kind == Kind.BANKS ? saveBank(id, input) : savePlace(kind, id, input);
		}
		catch (DuplicateKeyException ex) {
			throw ApiException.invalid(text(input.name()) + " already exists");
		}
		Record after = find(kind, saved);
		audit.record(admin, "master." + (id == null ? "create" : "update"), Json.lower(kind.name()), saved, masked(before), masked(after));
		return after;
	}

	@Transactional
	Record toggle(CurrentUser admin, Kind kind, String id) {
		Record before = find(kind, id);
		jdbc.sql("UPDATE " + kind.table + " SET active = NOT active WHERE code = :id").param("id", id).update();
		Record after = find(kind, id);
		audit.record(admin, "master.toggle", Json.lower(kind.name()), id, masked(before), masked(after));
		return after;
	}

	private String saveBank(String id, Input input) {
		String bankName = required(input.bankName(), 120, "Bank name");
		String accountName = required(input.accountName(), 120, "Account holder name");
		String number = text(input.accountNumber());
		String ifsc = text(input.ifsc()).toUpperCase(Locale.ROOT);
		if (!ACCOUNT.matcher(number).matches()) {
			throw ApiException.invalid("Enter a valid account number");
		}
		if (!IFSC.matcher(ifsc).matches()) {
			throw ApiException.invalid("Enter a valid IFSC code");
		}
		return jdbc.sql(id == null ? """
				INSERT INTO company_banks (code, bank_name, account_name, account_number, ifsc, branch, upi)
				VALUES (%s, :bank, :account, :number, :ifsc, :branch, :upi) RETURNING code""".formatted(Kind.BANKS.newCode)
				: """
				UPDATE company_banks SET bank_name = :bank, account_name = :account, account_number = :number, ifsc = :ifsc,
				  branch = :branch, upi = :upi WHERE code = :id RETURNING code""")
			.param("id", id)
			.param("bank", bankName)
			.param("account", accountName)
			.param("number", number)
			.param("ifsc", ifsc)
			.param("branch", limited(input.branch(), 160, "Branch"))
			.param("upi", limited(input.upi(), 80, "UPI ID"))
			.query(String.class)
			.single();
	}

	private String savePlace(Kind kind, String id, Input input) {
		String name = required(input.name(), 80, "Name");
		String extra = switch (kind) {
			case STATES -> parent("countries", input.countryId(), "Select a country");
			case CITIES -> parent("states", input.stateId(), "Select a state");
			default -> text(input.code());
		};
		String column = switch (kind) {
			case STATES -> "country_code";
			case CITIES -> "state_code";
			default -> "dial_code";
		};
		if (kind == Kind.COUNTRIES && !DIAL_CODE.matcher(extra).matches()) {
			throw ApiException.invalid("Enter the dialling code like +91");
		}
		// The unique constraint is case-sensitive, so "lucknow" next to "Lucknow" is checked here
		String sameParent = kind == Kind.COUNTRIES ? "" : " AND " + column + " = :extra";
		boolean taken = jdbc.sql("SELECT EXISTS (SELECT 1 FROM " + kind.table
				+ " WHERE lower(name) = lower(:name) AND code <> :id" + sameParent + ")")
			.param("name", name).param("id", text(id)).param("extra", extra).query(Boolean.class).single();
		if (taken) {
			throw ApiException.invalid(name + " already exists");
		}
		return jdbc.sql(id == null
				? "INSERT INTO " + kind.table + " (code, name, " + column + ") VALUES (" + kind.newCode + ", :name, :extra) RETURNING code"
				: "UPDATE " + kind.table + " SET name = :name, " + column + " = :extra WHERE code = :id RETURNING code")
			.param("id", id).param("name", name).param("extra", extra).query(String.class).single();
	}

	private String parent(String table, String id, String message) {
		boolean exists = jdbc.sql("SELECT EXISTS (SELECT 1 FROM " + table + " WHERE code = :id)").param("id", text(id))
			.query(Boolean.class).single();
		if (!exists) {
			throw ApiException.invalid(message);
		}
		return text(id);
	}

	private List<? extends Record> list(Kind kind) {
		return jdbc.sql(kind.select + " ORDER BY " + kind.order).query(kind.type).list();
	}

	private Record find(Kind kind, String id) {
		return jdbc.sql(kind.select + " WHERE code = :id").param("id", id).query(kind.type).optional()
			.map(Record.class::cast).orElseThrow(() -> ApiException.notFound("Record not found"));
	}

	/** The audit log never holds a full account number, but the last digits show that it was changed. */
	private static Record masked(Record row) {
		return row instanceof Bank bank ? new Bank(bank.id(), bank.bankName(), bank.accountName(),
				"****" + bank.accountNumber().substring(bank.accountNumber().length() - 4), bank.ifsc(), bank.branch(),
				bank.upi(), bank.active()) : row;
	}

	private static String required(String value, int max, String field) {
		String text = limited(value, max, field);
		if (text.isEmpty()) {
			throw ApiException.invalid(field + " is required");
		}
		return text;
	}

	private static String limited(String value, int max, String field) {
		String text = text(value);
		if (text.length() > max) {
			throw ApiException.invalid(field + " can have at most " + max + " characters");
		}
		return text;
	}

	private static String text(String value) {
		return Json.blankIfNull(value).trim();
	}

}
