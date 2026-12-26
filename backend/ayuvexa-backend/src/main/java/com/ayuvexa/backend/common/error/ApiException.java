package com.ayuvexa.backend.common.error;

import java.util.Map;

import org.springframework.http.HttpStatus;

/** A failure whose message is safe and useful to show to the user. */
public class ApiException extends RuntimeException {

	private final HttpStatus status;
	private final transient Map<String, String> errors;

	public ApiException(HttpStatus status, String message) {
		this(status, message, null);
	}

	public ApiException(HttpStatus status, String message, Map<String, String> errors) {
		super(message);
		this.status = status;
		this.errors = errors;
	}

	/** 401 makes the frontend sign the user out, so use it only for a missing session or a failed sign-in. */
	public static ApiException unauthorized(String message) {
		return new ApiException(HttpStatus.UNAUTHORIZED, message);
	}

	public static ApiException forbidden(String message) {
		return new ApiException(HttpStatus.FORBIDDEN, message);
	}

	public static ApiException notFound(String message) {
		return new ApiException(HttpStatus.NOT_FOUND, message);
	}

	public static ApiException conflict(String message) {
		return new ApiException(HttpStatus.CONFLICT, message);
	}

	public static ApiException invalid(String message) {
		return new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, message);
	}

	public static ApiException tooManyRequests(String message) {
		return new ApiException(HttpStatus.TOO_MANY_REQUESTS, message);
	}

	public HttpStatus getStatus() {
		return status;
	}

	public Map<String, String> getErrors() {
		return errors;
	}

}
