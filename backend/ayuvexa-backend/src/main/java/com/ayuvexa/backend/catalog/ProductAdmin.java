package com.ayuvexa.backend.catalog;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.ayuvexa.backend.auth.CurrentUser;
import com.ayuvexa.backend.common.AuditLog;
import com.ayuvexa.backend.common.BusinessTime;
import com.ayuvexa.backend.common.Json;
import com.ayuvexa.backend.common.StoredFiles;
import com.ayuvexa.backend.common.error.ApiException;
import com.ayuvexa.backend.wallet.Money;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What administrators do with products, batches and categories. */
@Service
public class ProductAdmin {

	private static final int MAX_STOCK = 10_000_000;

	private final JdbcClient jdbc;
	private final Catalog catalog;
	private final Stock stock;
	private final StoredFiles files;
	private final AuditLog audit;
	private final Clock clock;

	ProductAdmin(JdbcClient jdbc, Catalog catalog, Stock stock, StoredFiles files, AuditLog audit, Clock clock) {
		this.jdbc = jdbc;
		this.catalog = catalog;
		this.stock = stock;
		this.files = files;
		this.audit = audit;
		this.clock = clock;
	}

	/** The form sends the whole product back, numbers as text. Anything left out keeps its value. */
	record ProductInput(String name, String category, String size, BigDecimal mrp, BigDecimal dp, Long bv,
			Integer stock, String description, String sku, BigDecimal pv, String hsnCode, BigDecimal gstRate,
			String ingredients, String usage, String ayushLicenceNo, Integer reorderLevel, Boolean bestSeller,
			Integer version) {
	}

	record BatchInput(String batchNo, LocalDate mfgDate, LocalDate expiryDate, Integer receivedQty,
			BigDecimal costPrice) {
	}

	record BatchChange(Integer adjustQty, String status, String note) {
	}

	record Batch(long id, String productId, String batchNo, LocalDate mfgDate, LocalDate expiryDate, int receivedQty,
			int availableQty, int reservedQty, BigDecimal costPrice, String status) {
	}

	record LowStock(String productId, String name, int stock, int reorderLevel) {
	}

	record Expiring(long batchId, String productId, String name, String batchNo, LocalDate expiryDate,
			int availableQty) {
	}

	record Alerts(List<LowStock> lowStock, List<Expiring> expiring) {
	}

	record CategoryInput(String name, String icon, String tone, Integer sortOrder, Boolean active) {
	}

	record AdminCategory(String id, String name, String icon, String tone, int sortOrder, boolean active) {
	}

	private record Locked(long id, int stock, int version) {
	}

	@Transactional
	Product create(CurrentUser admin, ProductInput input) {
		String code = jdbc.sql("SELECT 'p' || nextval('product_code_seq')").query(String.class).single();
		String sku = text(input.sku(), 40, "SKU");
		check(input);
		long id;
		try {
			id = jdbc.sql("""
					INSERT INTO products (code, sku, name, category_code, mrp, dp, bv)
					VALUES (:code, :sku, :name, :category, :mrp, :dp, :bv) RETURNING id""")
				.param("code", code)
				.param("sku", sku == null || sku.isEmpty() ? code.toUpperCase(Locale.ROOT) : sku)
				.param("name", input.name().trim())
				.param("category", input.category())
				.param("mrp", input.mrp())
				.param("dp", input.dp())
				.param("bv", input.bv())
				.query(Long.class)
				.single();
		}
		catch (DuplicateKeyException ex) {
			throw ApiException.conflict("Another product already has this SKU");
		}
		stock.lock(List.of(id));
		writeDetails(id, input);
		if (input.stock() > 0) {
			stock.setTotal(id, 0, input.stock(), admin.userId());
		}
		Product created = catalog.forAdmin(code);
		audit.record(admin, "product.create", "product", code, null, created);
		return created;
	}

	@Transactional
	Product update(CurrentUser admin, String code, ProductInput input) {
		Locked locked = lock(code);
		if (input.version() != null && input.version() != locked.version()) {
			throw ApiException.conflict("This product has changed. Reload and try again.");
		}
		check(input);
		Product before = catalog.forAdmin(code);
		try {
			jdbc.sql("""
					UPDATE products SET name = :name, category_code = :category, mrp = :mrp, dp = :dp, bv = :bv,
					  sku = COALESCE(NULLIF(:sku, ''), sku), version = version + 1 WHERE id = :id""")
				.param("name", input.name().trim())
				.param("category", input.category())
				.param("mrp", input.mrp())
				.param("dp", input.dp())
				.param("bv", input.bv())
				.param("sku", text(input.sku(), 40, "SKU"))
				.param("id", locked.id())
				.update();
		}
		catch (DuplicateKeyException ex) {
			throw ApiException.conflict("Another product already has this SKU");
		}
		writeDetails(locked.id(), input);
		stock.setTotal(locked.id(), locked.stock(), input.stock(), admin.userId());
		Product after = catalog.forAdmin(code);
		audit.record(admin, "product.update", "product", code, before, after);
		return after;
	}

	@Transactional
	Product toggle(CurrentUser admin, String code) {
		Locked locked = lock(code);
		jdbc.sql("UPDATE products SET is_active = NOT is_active, version = version + 1 WHERE id = :id")
			.param("id", locked.id()).update();
		Product after = catalog.forAdmin(code);
		audit.record(admin, after.isActive() ? "product.show" : "product.hide", "product", code, null, null);
		return after;
	}

	@Transactional
	Product setImage(CurrentUser admin, String code, StoredFiles.Upload picture) {
		Locked locked = lock(code);
		long file = files.save("products", picture);
		jdbc.sql("UPDATE products SET image_file_id = :file, version = version + 1 WHERE id = :id")
			.param("file", file).param("id", locked.id()).update();
		audit.record(admin, "product.image", "product", code, null, Map.of("file", picture.name()));
		return catalog.forAdmin(code);
	}

	// ---------- batches ----------

	List<Batch> batches(String productCode) {
		catalog.forAdmin(productCode);
		return batches("p.code = :key", productCode);
	}

	@Transactional
	Batch receive(CurrentUser admin, String productCode, BatchInput input) {
		String batchNo = text(input.batchNo(), 40, "batch number");
		if (batchNo == null || batchNo.isEmpty()) {
			throw ApiException.invalid("Enter the batch number");
		}
		if (input.expiryDate() == null || !input.expiryDate().isAfter(BusinessTime.today(clock))) {
			throw ApiException.invalid("Enter an expiry date in the future");
		}
		if (input.mfgDate() != null && !input.mfgDate().isBefore(input.expiryDate())) {
			throw ApiException.invalid("The expiry date must be after the manufacturing date");
		}
		if (input.receivedQty() == null || input.receivedQty() < 1 || input.receivedQty() > MAX_STOCK) {
			throw ApiException.invalid("Enter the quantity received");
		}
		BigDecimal cost = input.costPrice() == null ? null : Money.positive(input.costPrice());
		Locked product = lock(productCode);
		long id;
		try {
			id = stock.receive(product.id(), batchNo, input.mfgDate(), input.expiryDate(), input.receivedQty(), cost,
					admin.userId());
		}
		catch (DuplicateKeyException ex) {
			throw ApiException.conflict("This product already has a batch with this number");
		}
		Batch batch = batch(id);
		audit.record(admin, "batch.receive", "batch", batchNo, null, batch);
		return batch;
	}

	@Transactional
	Batch change(CurrentUser admin, long batchId, BatchChange input) {
		String note = text(input.note(), 255, "note");
		if (note == null || note.isEmpty()) {
			throw ApiException.invalid("Enter a note explaining the change");
		}
		Locked product = lock(batch(batchId).productId());
		Batch before = batch(batchId);
		if (input.status() != null) {
			if (!input.status().equals("recalled")) {
				throw ApiException.invalid("A batch can only be recalled");
			}
			if (before.status().equals("recalled")) {
				throw ApiException.conflict("This batch has already been recalled");
			}
			stock.withdraw(product.id(), batchId, "RECALLED", note, admin.userId());
		}
		else {
			if (input.adjustQty() == null || input.adjustQty() == 0 || Math.abs((long) input.adjustQty()) > MAX_STOCK) {
				throw ApiException.invalid("Enter how many items to add or remove");
			}
			if (!before.status().equals("active")) {
				throw ApiException.conflict("This batch is no longer on sale");
			}
			stock.adjust(product.id(), batchId, input.adjustQty(), note, admin.userId());
		}
		Batch after = batch(batchId);
		audit.record(admin, input.status() != null ? "batch.recall" : "batch.adjust", "batch", before.batchNo(), before,
				Map.of("batch", after, "note", note));
		return after;
	}

	/** Part of the nightly job. */
	@Transactional
	public int removeExpired() {
		record Expired(long id, long productId) {
		}
		LocalDate today = BusinessTime.today(clock);
		List<Expired> found = jdbc.sql("SELECT id, product_id FROM product_batches WHERE status = 'ACTIVE' AND expiry_date <= :today")
			.param("today", today).query(Expired.class).list();
		if (!found.isEmpty()) {
			stock.lock(found.stream().map(Expired::productId).distinct().toList());
			found.forEach(batch -> stock.withdraw(batch.productId(), batch.id(), "EXPIRED", "Expired", null));
		}
		return found.size();
	}

	Alerts alerts(int days) {
		return new Alerts(
				jdbc.sql("""
						SELECT code AS product_id, name, stock, reorder_level FROM products
						WHERE is_active AND stock <= reorder_level ORDER BY stock, name""").query(LowStock.class).list(),
				jdbc.sql("""
						SELECT b.id AS batch_id, p.code AS product_id, p.name, b.batch_no, b.expiry_date, b.available_qty
						FROM product_batches b JOIN products p ON p.id = b.product_id
						WHERE b.status = 'ACTIVE' AND b.available_qty > 0 AND b.expiry_date <= :limit
						ORDER BY b.expiry_date, b.id""")
					.param("limit", BusinessTime.today(clock).plusDays(Math.max(0, Math.min(days, 3650))))
					.query(Expiring.class).list());
	}

	// ---------- categories ----------

	@Transactional
	AdminCategory createCategory(CurrentUser admin, CategoryInput input) {
		String name = requiredName(input.name(), 60);
		String slug = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
		String code = slug.length() > 30 ? slug.substring(0, 30).replaceAll("-$", "") : slug;
		if (code.isEmpty()) {
			throw ApiException.invalid("Use letters or numbers in the name");
		}
		int added = jdbc.sql("INSERT INTO categories (code, name) VALUES (:code, :name) ON CONFLICT DO NOTHING")
			.param("code", code).param("name", name).update();
		if (added == 0) {
			throw ApiException.conflict("This category already exists");
		}
		return saveCategory(admin, "category.create", code, input);
	}

	@Transactional
	AdminCategory updateCategory(CurrentUser admin, String code, CategoryInput input) {
		requiredName(input.name(), 60);
		return saveCategory(admin, "category.update", code, input);
	}

	private AdminCategory saveCategory(CurrentUser admin, String action, String code, CategoryInput input) {
		if (input.tone() != null && !input.tone().matches("#[0-9a-fA-F]{6}")) {
			throw ApiException.invalid("Enter a colour such as #e7a93b");
		}
		AdminCategory saved = jdbc.sql("""
				UPDATE categories SET name = :name, icon = COALESCE(:icon, icon), tone = COALESCE(:tone, tone),
				  sort_order = COALESCE(:sort::int, sort_order), active = COALESCE(:active::boolean, active)
				WHERE code = :code RETURNING code AS id, name, icon, tone, sort_order, active""")
			.param("name", input.name().trim())
			.param("icon", text(input.icon(), 40, "icon"))
			.param("tone", input.tone())
			.param("sort", input.sortOrder())
			.param("active", input.active())
			.param("code", code)
			.query(AdminCategory.class)
			.optional()
			.orElseThrow(() -> ApiException.notFound("Category not found"));
		audit.record(admin, action, "category", code, null, saved);
		return saved;
	}

	// ---------- helpers ----------

	private void check(ProductInput input) {
		requiredName(input.name(), 160);
		boolean known = input.category() != null && jdbc.sql("SELECT EXISTS (SELECT 1 FROM categories WHERE code = :code)")
			.param("code", input.category()).query(Boolean.class).single();
		if (!known) {
			throw ApiException.invalid("Select a category");
		}
		if (input.mrp() == null) {
			throw ApiException.invalid("Enter MRP");
		}
		if (input.dp() == null) {
			throw ApiException.invalid("Enter DP");
		}
		if (Money.positive(input.dp()).compareTo(Money.positive(input.mrp())) > 0) {
			throw ApiException.invalid("DP cannot be higher than MRP");
		}
		if (input.bv() == null || input.bv() < 0 || input.bv() > 1_000_000_000) {
			throw ApiException.invalid("Enter BV");
		}
		if (input.stock() == null || input.stock() < 0 || input.stock() > MAX_STOCK) {
			throw ApiException.invalid("Enter stock");
		}
		if (input.gstRate() != null && (input.gstRate().signum() < 0 || input.gstRate().compareTo(new BigDecimal(100)) > 0)) {
			throw ApiException.invalid("Enter a GST rate between 0 and 100");
		}
		if (input.pv() != null && (input.pv().signum() < 0 || input.pv().compareTo(new BigDecimal(1_000_000_000)) > 0)) {
			throw ApiException.invalid("Enter PV");
		}
		if (input.hsnCode() != null && !input.hsnCode().isBlank() && !input.hsnCode().trim().matches("\\d{4,8}")) {
			throw ApiException.invalid("An HSN code has 4 to 8 digits");
		}
		if (input.reorderLevel() != null && input.reorderLevel() < 0) {
			throw ApiException.invalid("Enter the reorder level");
		}
	}

	private void writeDetails(long id, ProductInput input) {
		jdbc.sql("""
				UPDATE products SET size = COALESCE(:size, size), description = COALESCE(:description, description),
				  pv = COALESCE(:pv::numeric, pv), hsn_code = COALESCE(:hsn, hsn_code), gst_rate = COALESCE(:gst::numeric, gst_rate),
				  ingredients = COALESCE(:ingredients, ingredients), usage_instructions = COALESCE(:usage, usage_instructions),
				  ayush_licence_no = COALESCE(:licence, ayush_licence_no),
				  reorder_level = COALESCE(:reorder::int, reorder_level), best_seller = COALESCE(:best::boolean, best_seller)
				WHERE id = :id""")
			.param("size", text(input.size(), 30, "size"))
			.param("description", text(input.description(), 5000, "description"))
			.param("pv", input.pv())
			.param("hsn", text(input.hsnCode(), 8, "HSN code"))
			.param("gst", input.gstRate())
			.param("ingredients", text(input.ingredients(), 5000, "ingredients"))
			.param("usage", text(input.usage(), 5000, "usage"))
			.param("licence", text(input.ayushLicenceNo(), 60, "licence number"))
			.param("reorder", input.reorderLevel())
			.param("best", input.bestSeller())
			.param("id", id)
			.update();
	}

	private Locked lock(String code) {
		return jdbc.sql("SELECT id, stock, version FROM products WHERE code = :code FOR UPDATE").param("code", code)
			.query(Locked.class).optional().orElseThrow(Catalog::notFound);
	}

	private Batch batch(long id) {
		return batches("b.id = :key", id).stream().findFirst().orElseThrow(() -> ApiException.notFound("Batch not found"));
	}

	private List<Batch> batches(String condition, Object key) {
		return jdbc.sql("""
				SELECT b.id, p.code AS product_id, b.batch_no, b.mfg_date, b.expiry_date, b.received_qty, b.available_qty,
				       b.reserved_qty, b.cost_price, lower(b.status) AS status
				FROM product_batches b JOIN products p ON p.id = b.product_id WHERE """ + " " + condition + " ORDER BY b.id DESC")
			.param("key", key).query(Batch.class).list();
	}

	private static String requiredName(String name, int max) {
		if (Json.blankIfNull(name).isBlank()) {
			throw ApiException.invalid("Enter a name");
		}
		return text(name, max, "name");
	}

	private static String text(String value, int max, String field) {
		if (value == null) {
			return null;
		}
		if (value.trim().length() > max) {
			throw ApiException.invalid("Use at most " + max + " characters for the " + field);
		}
		return value.trim();
	}

}
