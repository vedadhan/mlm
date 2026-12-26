package com.ayuvexa.backend.order;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import com.ayuvexa.backend.catalog.Catalog;
import com.ayuvexa.backend.catalog.Product;
import com.ayuvexa.backend.common.error.ApiException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The member's saved cart. It holds products and quantities only; prices are always read fresh. */
@Service
class Carts {

	private final JdbcClient jdbc;
	private final Catalog catalog;

	Carts(JdbcClient jdbc, Catalog catalog) {
		this.jdbc = jdbc;
		this.catalog = catalog;
	}

	record Line(Product product, int qty) {
	}

	record Totals(BigDecimal mrp, BigDecimal dp, long bv) {
	}

	record Warning(String productId, String message) {
	}

	record Cart(List<Line> lines, int count, Totals totals, List<Warning> warnings) {
	}

	record Items(List<OrderRequest.Line> items) {
	}

	private record Saved(String code, int qty) {
	}

	Map<String, Integer> quantities(String memberCode) {
		Map<String, Integer> result = new LinkedHashMap<>();
		jdbc.sql("""
				SELECT p.code, i.qty FROM cart_items i JOIN carts c ON c.id = i.cart_id JOIN members m ON m.id = c.member_id
				JOIN products p ON p.id = i.product_id WHERE m.code = :code ORDER BY i.created_at, p.id""")
			.param("code", memberCode).query(Saved.class).list().forEach(saved -> result.put(saved.code(), saved.qty()));
		return result;
	}

	Cart get(String memberCode) {
		Map<String, Integer> saved = quantities(memberCode);
		Map<String, Product> products = catalog.byCode(saved.keySet());
		List<Line> lines = new ArrayList<>();
		List<Warning> warnings = new ArrayList<>();
		saved.forEach((code, qty) -> {
			Product product = products.get(code);
			lines.add(new Line(product, qty));
			if (!product.isActive()) {
				warnings.add(new Warning(code, "No longer available"));
			}
			else if (product.stock() < qty) {
				warnings.add(new Warning(code, product.stock() == 0 ? "Out of stock" : "Only " + product.stock() + " left"));
			}
		});
		return new Cart(lines, lines.stream().mapToInt(Line::qty).sum(),
				new Totals(total(lines, Product::mrp), total(lines, Product::dp),
						lines.stream().mapToLong(line -> line.product().bv() * line.qty()).sum()),
				warnings);
	}

	@Transactional
	Cart add(String memberCode, OrderRequest.Line line) {
		save(memberCode, line.productId(), quantity(line.qty(), 1), "LEAST(cart_items.qty + EXCLUDED.qty, 99)");
		return get(memberCode);
	}

	@Transactional
	Cart set(String memberCode, String productCode, Integer qty) {
		if (quantity(qty, 0) == 0) {
			return remove(memberCode, productCode);
		}
		save(memberCode, productCode, qty, "EXCLUDED.qty");
		return get(memberCode);
	}

	/** Keeps the larger quantity. A browser cart can be old, so products that are gone are skipped. */
	@Transactional
	Cart merge(String memberCode, Items browser) {
		List<OrderRequest.Line> items = browser.items() == null ? List.of() : browser.items();
		if (items.size() > 200) {
			throw ApiException.invalid("Too many products");
		}
		Map<String, Product> known = catalog.byCode(items.stream().map(OrderRequest.Line::productId)
			.filter(code -> code != null).distinct().toList());
		for (OrderRequest.Line line : items) {
			if (line.productId() != null && known.containsKey(line.productId()) && known.get(line.productId()).isActive()) {
				save(memberCode, line.productId(), quantity(line.qty(), 1), "GREATEST(cart_items.qty, EXCLUDED.qty)");
			}
		}
		return get(memberCode);
	}

	@Transactional
	Cart remove(String memberCode, String productCode) {
		jdbc.sql("""
				DELETE FROM cart_items WHERE product_id = (SELECT id FROM products WHERE code = :product)
				AND cart_id = (SELECT c.id FROM carts c JOIN members m ON m.id = c.member_id WHERE m.code = :member)""")
			.param("product", productCode).param("member", memberCode).update();
		return get(memberCode);
	}

	@Transactional
	Cart clear(String memberCode) {
		jdbc.sql("""
				DELETE FROM cart_items
				WHERE cart_id = (SELECT c.id FROM carts c JOIN members m ON m.id = c.member_id WHERE m.code = :member)""")
			.param("member", memberCode).update();
		return get(memberCode);
	}

	/** @param onExisting a constant from this class, never user input */
	private void save(String memberCode, String productCode, int qty, String onExisting) {
		jdbc.sql("INSERT INTO carts (member_id) SELECT id FROM members WHERE code = :member ON CONFLICT DO NOTHING")
			.param("member", memberCode).update();
		int saved = jdbc.sql("""
				INSERT INTO cart_items (cart_id, product_id, qty)
				SELECT c.id, p.id, :qty FROM carts c JOIN members m ON m.id = c.member_id, products p
				WHERE m.code = :member AND p.code = :product AND p.is_active
				ON CONFLICT (cart_id, product_id) DO UPDATE SET qty = """ + " " + onExisting)
			.param("qty", qty).param("member", memberCode).param("product", productCode).update();
		if (saved == 0) {
			throw ApiException.notFound("Product not found");
		}
	}

	private static int quantity(Integer qty, int min) {
		if (qty == null || qty < min || qty > OrderPlacement.MAX_QTY) {
			throw ApiException.invalid("Choose a quantity from " + min + " to " + OrderPlacement.MAX_QTY);
		}
		return qty;
	}

	private static BigDecimal total(List<Line> lines, Function<Product, BigDecimal> value) {
		return lines.stream().map(line -> value.apply(line.product()).multiply(BigDecimal.valueOf(line.qty())))
			.reduce(BigDecimal.ZERO, BigDecimal::add);
	}

}
