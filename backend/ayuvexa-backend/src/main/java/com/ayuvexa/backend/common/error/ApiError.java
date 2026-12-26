package com.ayuvexa.backend.common.error;

import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.springframework.http.HttpStatusCode;

/** The error body the frontend reads. {@code message} is shown to the user as it is. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiError(int status, String message, Map<String, String> errors) {

	public static ApiError of(HttpStatusCode status) {
		return new ApiError(status.value(), defaultMessage(status.value()), null);
	}

	private static String defaultMessage(int status) {
		return switch (status) {
			case 400 -> "The request could not be read";
			case 401 -> "Your session has expired. Please sign in again.";
			case 403 -> "You do not have permission to perform this action";
			case 404 -> "Not found";
			case 405 -> "This action is not supported";
			case 413 -> "The file is too large";
			case 415 -> "This content type is not supported";
			case 429 -> "Too many attempts. Please try again later.";
			default -> status >= 500 ? "Something went wrong. Please try again." : "The request could not be completed";
		};
	}

}
