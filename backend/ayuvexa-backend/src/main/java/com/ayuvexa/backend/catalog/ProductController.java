package com.ayuvexa.backend.catalog;

import java.time.Duration;
import java.util.List;

import com.ayuvexa.backend.auth.PublicEndpoint;
import com.ayuvexa.backend.common.StoredFiles;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ProductController {

	private final Catalog catalog;
	private final StoredFiles files;

	ProductController(Catalog catalog, StoredFiles files) {
		this.catalog = catalog;
		this.files = files;
	}

	@PublicEndpoint
	@GetMapping("/products")
	List<Product> products(@RequestParam(required = false) String category, @RequestParam(required = false) String q,
			@RequestParam(defaultValue = "false") boolean bestSeller) {
		return catalog.shop(category, q, bestSeller);
	}

	@PublicEndpoint
	@GetMapping("/products/{productId}")
	Product product(@PathVariable String productId) {
		return catalog.visible(productId);
	}

	@PublicEndpoint
	@GetMapping("/products/{productId}/image")
	ResponseEntity<byte[]> image(@PathVariable String productId) {
		var image = catalog.image(productId);
		return ResponseEntity.ok()
			.contentType(MediaType.parseMediaType(image.contentType()))
			.cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic())
			.body(files.read(image));
	}

	@PublicEndpoint
	@GetMapping("/categories")
	List<Catalog.Category> categories() {
		return catalog.categories();
	}

}
