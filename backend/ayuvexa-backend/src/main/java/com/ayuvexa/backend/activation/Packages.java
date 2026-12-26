package com.ayuvexa.backend.activation;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import com.ayuvexa.backend.auth.CurrentUser;
import com.ayuvexa.backend.common.AuditLog;
import com.ayuvexa.backend.common.Json;
import com.ayuvexa.backend.common.error.ApiException;
import com.ayuvexa.backend.wallet.Money;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Joining packages. An activation copies the name, price and BV, so changes here never alter past ones. */
@Service
class Packages {

	private static final String COLUMNS = "code AS id, name, amount, bv, pv, active";

	private final JdbcClient jdbc;
	private final AuditLog audit;

	Packages(JdbcClient jdbc, AuditLog audit) {
		this.jdbc = jdbc;
		this.audit = audit;
	}

	record JoiningPackage(String id, String name, BigDecimal amount, long bv, BigDecimal pv, boolean active) {
	}

	/** Anything left out keeps its value; a new package starts active. */
	record PackageInput(String name, BigDecimal amount, Long bv, BigDecimal pv, Boolean active) {
	}

	List<JoiningPackage> all() {
		return jdbc.sql("SELECT " + COLUMNS + " FROM activation_packages ORDER BY amount, code")
			.query(JoiningPackage.class).list();
	}

	/** Empty when the package does not exist or is no longer sold. */
	Optional<JoiningPackage> onSale(String id) {
		return find(id).filter(JoiningPackage::active);
	}

	@Transactional
	JoiningPackage create(CurrentUser admin, PackageInput input) {
		if (input.amount() == null || input.bv() == null) {
			throw ApiException.invalid("Enter the price and the BV");
		}
		String name = name(input.name());
		check(input);
		String slug = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
		String id = slug.substring(0, Math.min(20, slug.length())).replaceAll("-$", "");
		if (id.isEmpty()) {
			throw ApiException.invalid("Use letters or numbers in the name");
		}
		int added = jdbc.sql("""
				INSERT INTO activation_packages (code, name, amount, bv, pv, active)
				VALUES (:id, :name, :amount, :bv, COALESCE(:pv::numeric, 0), COALESCE(:active::boolean, TRUE))
				ON CONFLICT DO NOTHING""")
			.param("id", id)
			.param("name", name)
			.param("amount", input.amount())
			.param("bv", input.bv())
			.param("pv", input.pv())
			.param("active", input.active())
			.update();
		if (added == 0) {
			throw ApiException.conflict("A package with a similar name already exists");
		}
		JoiningPackage created = find(id).orElseThrow();
		audit.record(admin, "package.create", "package", id, null, created);
		return created;
	}

	@Transactional
	JoiningPackage update(CurrentUser admin, String id, PackageInput input) {
		String name = input.name() == null ? null : name(input.name());
		check(input);
		JoiningPackage before = find(id).orElseThrow(() -> ApiException.notFound("Package not found"));
		jdbc.sql("""
				UPDATE activation_packages SET name = COALESCE(:name, name), amount = COALESCE(:amount::numeric, amount),
				  bv = COALESCE(:bv::bigint, bv), pv = COALESCE(:pv::numeric, pv), active = COALESCE(:active::boolean, active)
				WHERE code = :id""")
			.param("name", name)
			.param("amount", input.amount())
			.param("bv", input.bv())
			.param("pv", input.pv())
			.param("active", input.active())
			.param("id", id)
			.update();
		JoiningPackage after = find(id).orElseThrow();
		audit.record(admin, "package.update", "package", id, before, after);
		return after;
	}

	private Optional<JoiningPackage> find(String id) {
		return jdbc.sql("SELECT " + COLUMNS + " FROM activation_packages WHERE code = :id").param("id", Json.blankIfNull(id))
			.query(JoiningPackage.class).optional();
	}

	private static String name(String value) {
		String name = Json.blankIfNull(value).trim();
		if (name.isEmpty() || name.length() > 80) {
			throw ApiException.invalid("Enter a name, using at most 80 characters");
		}
		return name;
	}

	private static void check(PackageInput input) {
		if (input.amount() != null) {
			Money.positive(input.amount());
		}
		if (input.bv() != null && (input.bv() < 0 || input.bv() > 1_000_000_000)) {
			throw ApiException.invalid("Enter BV");
		}
		if (input.pv() != null && (input.pv().signum() < 0 || input.pv().compareTo(new BigDecimal(1_000_000_000)) > 0)) {
			throw ApiException.invalid("Enter PV");
		}
	}

}
