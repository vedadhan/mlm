package com.ayuvexa.backend.catalog;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.ayuvexa.backend.common.Json;
import com.ayuvexa.backend.common.StoredFiles.StoredFile;
import com.ayuvexa.backend.common.error.ApiException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Reads products and categories. */
@Component
public class Catalog {

	private static final String SELECT = """
			SELECT p.*, (SELECT MIN(b.expiry_date) FROM product_batches b
			             WHERE b.product_id = p.id AND b.status = 'ACTIVE' AND b.available_qty > 0) AS next_expiry
			FROM products p
			""";

	private final JdbcClient jdbc;

	Catalog(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	public record Category(String id, String name, String icon, String tone) {
	}

	List<Product> shop(String category, String search, boolean bestSellersOnly) {
		return jdbc.sql(SELECT + """
				WHERE p.is_active AND (:category = '' OR p.category_code = :category) AND (NOT :best OR p.best_seller)
				  AND strpos(lower(p.name), lower(:search)) > 0
				ORDER BY p.id""")
			.param("category", Json.blankIfNull(category))
			.param("best", bestSellersOnly)
			.param("search", Json.blankIfNull(search).trim())
			.query((row, n) -> Product.forShop(row))
			.list();
	}

	Product visible(String code) {
		return jdbc.sql(SELECT + "WHERE p.code = :code AND p.is_active").param("code", code)
			.query((row, n) -> Product.forShop(row)).optional().orElseThrow(Catalog::notFound);
	}

	/** Includes hidden products, so that a cart can explain why it cannot be ordered. */
	public Map<String, Product> byCode(Collection<String> codes) {
		if (codes.isEmpty()) {
			return Map.of();
		}
		return jdbc.sql(SELECT + "WHERE p.code IN (:codes)").param("codes", codes)
			.query((row, n) -> Product.forShop(row)).list().stream()
			.collect(Collectors.toMap(Product::id, Function.identity()));
	}

	List<Product> all() {
		return jdbc.sql(SELECT + "ORDER BY p.id").query((row, n) -> Product.forAdmin(row)).list();
	}

	Product forAdmin(String code) {
		return jdbc.sql(SELECT + "WHERE p.code = :code").param("code", code)
			.query((row, n) -> Product.forAdmin(row)).optional().orElseThrow(Catalog::notFound);
	}

	StoredFile image(String code) {
		return jdbc.sql("""
				SELECT f.storage_key, f.file_name, f.content_type
				FROM products p JOIN stored_files f ON f.id = p.image_file_id WHERE p.code = :code""")
			.param("code", code).query(StoredFile.class).optional()
			.orElseThrow(() -> ApiException.notFound("This product has no picture"));
	}

	public List<Category> categories() {
		return jdbc.sql("SELECT code AS id, name, icon, tone FROM categories WHERE active ORDER BY sort_order, code")
			.query(Category.class).list();
	}

	static ApiException notFound() {
		return ApiException.notFound("Product not found");
	}

}
