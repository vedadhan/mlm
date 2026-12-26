package com.mlm.ecommerce.common;

import java.util.Map;

import com.mlm.ecommerce.auth.PublicEndpoint;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class HealthController {

	@PublicEndpoint
	@GetMapping("/health")
	Map<String, String> health() {
		return Map.of("status", "UP");
	}

}
