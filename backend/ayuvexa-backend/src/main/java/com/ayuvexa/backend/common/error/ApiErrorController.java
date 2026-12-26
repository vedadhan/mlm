package com.ayuvexa.backend.common.error;

import com.ayuvexa.backend.auth.PublicEndpoint;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Covers failures outside the controllers, such as an exception in a filter. */
@RestController
class ApiErrorController implements ErrorController {

	@PublicEndpoint
	@RequestMapping("/error")
	ResponseEntity<ApiError> error(HttpServletRequest request) {
		Object code = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
		HttpStatusCode status = HttpStatusCode.valueOf(code instanceof Integer value ? value : 404);
		return ResponseEntity.status(status).body(ApiError.of(status));
	}

}
