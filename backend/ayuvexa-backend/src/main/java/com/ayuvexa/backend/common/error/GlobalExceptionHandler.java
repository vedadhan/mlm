package com.ayuvexa.backend.common.error;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeSet;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** Turns every failure into an {@link ApiError}. Internal details go to the log, never to the caller. */
@RestControllerAdvice
class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

	@ExceptionHandler
	ResponseEntity<Object> onApiException(ApiException ex) {
		return ResponseEntity.status(ex.getStatus())
			.body(new ApiError(ex.getStatus().value(), ex.getMessage(), ex.getErrors()));
	}

	@ExceptionHandler
	ResponseEntity<Object> onAccessDenied(AccessDeniedException ex) {
		return respond(HttpStatus.FORBIDDEN);
	}

	@ExceptionHandler
	ResponseEntity<Object> onStaleData(OptimisticLockingFailureException ex) {
		return ResponseEntity.status(HttpStatus.CONFLICT)
			.body(new ApiError(409, "Someone else changed this record. Reload and try again.", null));
	}

	@ExceptionHandler
	ResponseEntity<Object> onConstraint(DataIntegrityViolationException ex) {
		log.warn("Database constraint rejected a change", ex);
		return ResponseEntity.status(HttpStatus.CONFLICT)
			.body(new ApiError(409, "This conflicts with an existing record", null));
	}

	@ExceptionHandler
	ResponseEntity<Object> onUnexpected(Exception ex) {
		log.error("Unhandled exception", ex);
		return respond(HttpStatus.INTERNAL_SERVER_ERROR);
	}

	@Override
	protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		Map<String, String> errors = new LinkedHashMap<>();
		for (FieldError error : ex.getBindingResult().getFieldErrors()) {
			errors.putIfAbsent(error.getField(), error.getDefaultMessage());
		}
		ex.getBindingResult().getGlobalErrors()
			.forEach(error -> errors.putIfAbsent(error.getObjectName(), error.getDefaultMessage()));
		return ResponseEntity.unprocessableContent()
			.body(new ApiError(422, String.join(". ", new TreeSet<>(errors.values())), errors));
	}

	@Override
	protected ResponseEntity<Object> handleMaxUploadSizeExceededException(MaxUploadSizeExceededException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		return ResponseEntity.unprocessableContent()
			.body(new ApiError(422, "The file must be 2 MB or smaller", null));
	}

	@Override
	protected ResponseEntity<Object> handleHandlerMethodValidationException(HandlerMethodValidationException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		String message = String.join(". ",
				new TreeSet<>(ex.getAllErrors().stream().map(error -> error.getDefaultMessage()).toList()));
		return ResponseEntity.unprocessableContent().body(new ApiError(422, message, null));
	}

	@Override
	protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
			HttpStatusCode status, WebRequest request) {
		if (status.is5xxServerError()) {
			log.error("Request failed", ex);
		}
		return ResponseEntity.status(status).headers(headers).body(ApiError.of(status));
	}

	private static ResponseEntity<Object> respond(HttpStatus status) {
		return ResponseEntity.status(status).body(ApiError.of(status));
	}

}
