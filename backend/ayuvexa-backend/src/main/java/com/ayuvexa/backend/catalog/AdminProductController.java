package com.ayuvexa.backend.catalog;

import java.util.List;

import com.ayuvexa.backend.auth.CurrentUser;
import com.ayuvexa.backend.auth.Permission;
import com.ayuvexa.backend.auth.RequirePermission;
import com.ayuvexa.backend.common.StoredFiles;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/admin")
class AdminProductController {

	private final Catalog catalog;
	private final ProductAdmin products;

	AdminProductController(Catalog catalog, ProductAdmin products) {
		this.catalog = catalog;
		this.products = products;
	}

	@RequirePermission(Permission.PRODUCTS_MANAGE)
	@GetMapping("/products")
	List<Product> all() {
		return catalog.all();
	}

	@RequirePermission(Permission.PRODUCTS_MANAGE)
	@PostMapping("/products")
	@ResponseStatus(HttpStatus.CREATED)
	Product create(@AuthenticationPrincipal CurrentUser admin, @RequestBody ProductAdmin.ProductInput body) {
		return products.create(admin, body);
	}

	@RequirePermission(Permission.PRODUCTS_MANAGE)
	@PutMapping("/products/{productId}")
	Product update(@AuthenticationPrincipal CurrentUser admin, @PathVariable String productId,
			@RequestBody ProductAdmin.ProductInput body) {
		return products.update(admin, productId, body);
	}

	@RequirePermission(Permission.PRODUCTS_MANAGE)
	@PostMapping("/products/{productId}/toggle")
	Product toggle(@AuthenticationPrincipal CurrentUser admin, @PathVariable String productId) {
		return products.toggle(admin, productId);
	}

	@RequirePermission(Permission.PRODUCTS_MANAGE)
	@PostMapping("/products/{productId}/image")
	Product image(@AuthenticationPrincipal CurrentUser admin, @PathVariable String productId,
			@RequestParam("file") MultipartFile file) {
		return products.setImage(admin, productId, StoredFiles.image(file));
	}

	@RequirePermission(Permission.PRODUCTS_MANAGE)
	@GetMapping("/products/{productId}/batches")
	List<ProductAdmin.Batch> batches(@PathVariable String productId) {
		return products.batches(productId);
	}

	@RequirePermission(Permission.PRODUCTS_MANAGE)
	@PostMapping("/products/{productId}/batches")
	@ResponseStatus(HttpStatus.CREATED)
	ProductAdmin.Batch receive(@AuthenticationPrincipal CurrentUser admin, @PathVariable String productId,
			@RequestBody ProductAdmin.BatchInput body) {
		return products.receive(admin, productId, body);
	}

	@RequirePermission(Permission.PRODUCTS_MANAGE)
	@PatchMapping("/batches/{batchId}")
	ProductAdmin.Batch changeBatch(@AuthenticationPrincipal CurrentUser admin, @PathVariable long batchId,
			@RequestBody ProductAdmin.BatchChange body) {
		return products.change(admin, batchId, body);
	}

	@RequirePermission(Permission.PRODUCTS_MANAGE)
	@GetMapping("/inventory/alerts")
	ProductAdmin.Alerts alerts(@RequestParam(defaultValue = "90") int expiringInDays) {
		return products.alerts(expiringInDays);
	}

	@RequirePermission(Permission.PRODUCTS_MANAGE)
	@PostMapping("/categories")
	@ResponseStatus(HttpStatus.CREATED)
	ProductAdmin.AdminCategory createCategory(@AuthenticationPrincipal CurrentUser admin,
			@RequestBody ProductAdmin.CategoryInput body) {
		return products.createCategory(admin, body);
	}

	@RequirePermission(Permission.PRODUCTS_MANAGE)
	@PutMapping("/categories/{id}")
	ProductAdmin.AdminCategory updateCategory(@AuthenticationPrincipal CurrentUser admin, @PathVariable String id,
			@RequestBody ProductAdmin.CategoryInput body) {
		return products.updateCategory(admin, id, body);
	}

}
