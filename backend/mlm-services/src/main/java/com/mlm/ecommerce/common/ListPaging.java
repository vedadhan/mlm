package com.mlm.ecommerce.common;

import java.util.List;

import com.mlm.ecommerce.common.error.ApiException;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/**
 * Adds optional {@code page} and {@code size} to every endpoint that returns a list. The body stays a bare
 * array, as the frontend expects, and the full count goes into {@code X-Total-Count}.
 */
@RestControllerAdvice
class ListPaging implements ResponseBodyAdvice<Object> {

	private static final int MAX_SIZE = 500;

	@Override
	public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
		return List.class.isAssignableFrom(returnType.getParameterType());
	}

	@Override
	public Object beforeBodyWrite(Object body, MethodParameter returnType, MediaType contentType,
			Class<? extends HttpMessageConverter<?>> converterType, ServerHttpRequest request,
			ServerHttpResponse response) {
		if (!(body instanceof List<?> list) || request.getMethod() != HttpMethod.GET
				|| !(request instanceof ServletServerHttpRequest servlet)) {
			return body;
		}
		response.getHeaders().set("X-Total-Count", String.valueOf(list.size()));
		String size = servlet.getServletRequest().getParameter("size");
		String page = servlet.getServletRequest().getParameter("page");
		if (size == null && page == null) {
			return body;
		}
		int limit = number(size, 50, 1, MAX_SIZE);
		long from = Math.min(list.size(), (long) number(page, 0, 0, Integer.MAX_VALUE) * limit);
		return list.subList((int) from, (int) Math.min(list.size(), from + limit));
	}

	private static int number(String value, int fallback, int min, int max) {
		if (value == null) {
			return fallback;
		}
		try {
			int number = Integer.parseInt(value);
			if (number >= min && number <= max) {
				return number;
			}
		}
		catch (NumberFormatException ex) {
			// reported below
		}
		throw ApiException.invalid("Page must be 0 or more, and size between 1 and " + MAX_SIZE);
	}

}
