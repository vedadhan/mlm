package com.ayuvexa.backend.activation;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

import com.ayuvexa.backend.auth.CurrentUser;
import com.ayuvexa.backend.common.AuditLog;
import com.ayuvexa.backend.common.Json;
import com.ayuvexa.backend.common.error.ApiException;
import com.ayuvexa.backend.wallet.Money;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/** Joining packages. An activation copies the name, price and BV, so changes here never alter past ones. */
@Service
class Packages {

	private static final int MAX_ITEMS = 50;
	private static final String SELECT = """
			SELECT p.*, (SELECT json_agg(json_build_object('productId', r.code, 'name', r.name, 'qty', i.qty) ORDER BY r.name, r.id)::text
			             FROM package_items i JOIN products r ON r.id = i.product_id WHERE i.package_code = p.code) AS items
			FROM activation_packages p
			""";

	private final JdbcClient jdbc;
	private final AuditLog audit;
	private final JsonMapper json;

	Packages(JdbcClient jdbc, AuditLog audit, JsonMapper json) {
		this.jdbc = jdbc;
		this.audit = audit;
		this.json = json;
	}

	record PackageItem(String productId, String name, int qty) {
	}

	/**
	 * @param directBonus for the sponsor; zero to pay {@code direct.percent} of the BV
	 * @param weeklyCap most matching bonus a week for members with this package; zero to use the general cap
	 * @param items what the kit contains; its stock is taken when an ID is activated
	 */
	record JoiningPackage(String id, String name, BigDecimal amount, long bv, BigDecimal pv, BigDecimal directBonus,
			BigDecimal weeklyCap, boolean active, List<PackageItem> items) {
	}

	record ItemInput(String productId, Integer qty) {
	}

	/** Anything left out keeps its value; a new package starts active. */
	record PackageInput(String name, BigDecimal amount, Long bv, BigDecimal pv, BigDecimal directBonus,
			BigDecimal weeklyCap, Boolean active, List<ItemInput> items) {
	}

	List<JoiningPackage> all() {
		return jdbc.sql(SELECT + "ORDER BY p.amount, p.code").query(this::map).list();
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
				INSERT INTO activation_packages (code, name, amount, bv, pv, direct_bonus, weekly_cap, active)
				VALUES (:id, :name, :amount, :bv, COALESCE(:pv::numeric, 0), COALESCE(:direct::numeric, 0),
				        COALESCE(:cap::numeric, 0), COALESCE(:active::boolean, TRUE))
				ON CONFLICT DO NOTHING""")
			.param("id", id)
			.param("name", name)
			.param("amount", input.amount())
			.param("bv", input.bv())
			.param("pv", input.pv())
			.param("direct", input.directBonus())
			.param("cap", input.weeklyCap())
			.param("active", input.active())
			.update();
		if (added == 0) {
			throw ApiException.conflict("A package with a similar name already exists");
		}
		saveItems(id, input.items());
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
				  bv = COALESCE(:bv::bigint, bv), pv = COALESCE(:pv::numeric, pv),
				  direct_bonus = COALESCE(:direct::numeric, direct_bonus), weekly_cap = COALESCE(:cap::numeric, weekly_cap),
				  active = COALESCE(:active::boolean, active)
				WHERE code = :id""")
			.param("name", name)
			.param("amount", input.amount())
			.param("bv", input.bv())
			.param("pv", input.pv())
			.param("direct", input.directBonus())
			.param("cap", input.weeklyCap())
			.param("active", input.active())
			.param("id", id)
			.update();
		saveItems(id, input.items());
		JoiningPackage after = find(id).orElseThrow();
		audit.record(admin, "package.update", "package", id, before, after);
		return after;
	}

	private Optional<JoiningPackage> find(String id) {
		return jdbc.sql(SELECT + "WHERE p.code = :id").param("id", Json.blankIfNull(id)).query(this::map).optional();
	}

	private JoiningPackage map(ResultSet row, int n) throws SQLException {
		String items = row.getString("items");
		return new JoiningPackage(row.getString("code"), row.getString("name"), row.getBigDecimal("amount"),
				row.getLong("bv"), row.getBigDecimal("pv"), row.getBigDecimal("direct_bonus"), row.getBigDecimal("weekly_cap"),
				row.getBoolean("active"), items == null ? List.of() : List.of(json.readValue(items, PackageItem[].class)));
	}

	/** Replaces the whole content; null leaves it as it is. */
	private void saveItems(String id, List<ItemInput> items) {
		if (items == null) {
			return;
		}
		if (items.size() > MAX_ITEMS) {
			throw ApiException.invalid("A package can contain at most " + MAX_ITEMS + " products");
		}
		jdbc.sql("DELETE FROM package_items WHERE package_code = :id").param("id", id).update();
		Set<String> seen = new HashSet<>();
		for (ItemInput item : items) {
			if (item == null || item.productId() == null || item.qty() == null || item.qty() < 1 || item.qty() > 99) {
				throw ApiException.invalid("Choose a product and a quantity from 1 to 99");
			}
			if (!seen.add(item.productId())) {
				throw ApiException.invalid("Each product can be added once");
			}
			int saved = jdbc.sql("""
					INSERT INTO package_items (package_code, product_id, qty)
					SELECT :id, id, :qty FROM products WHERE code = :product""")
				.param("id", id).param("qty", item.qty()).param("product", item.productId()).update();
			if (saved == 0) {
				throw ApiException.invalid("Product " + item.productId() + " does not exist");
			}
		}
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
		for (BigDecimal amount : Arrays.asList(input.directBonus(), input.weeklyCap())) {
			if (amount != null && amount.signum() != 0) {
				Money.positive(amount);
			}
		}
		if (input.directBonus() != null && input.amount() != null && input.directBonus().compareTo(input.amount()) > 0) {
			throw ApiException.invalid("The direct referral bonus is more than the package costs");
		}
	}

}
