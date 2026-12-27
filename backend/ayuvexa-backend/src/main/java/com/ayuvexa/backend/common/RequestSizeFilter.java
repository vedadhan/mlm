package com.ayuvexa.backend.common;

import java.io.IOException;

import com.ayuvexa.backend.common.error.ApiError;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.json.JsonMapper;

/**
 * Limits request bodies that are kept in memory, so that nobody can exhaust it with a few huge requests.
 * File uploads have their own limit (spring.servlet.multipart).
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class RequestSizeFilter extends OncePerRequestFilter {

	static final int MAX_BYTES = 1024 * 1024;

	private final JsonMapper json;

	RequestSizeFilter(JsonMapper json) {
		this.json = json;
	}

	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		String type = request.getContentType();
		return type != null && type.regionMatches(true, 0, "multipart/", 0, 10);
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		if (request.getContentLengthLong() > MAX_BYTES) {
			response.setStatus(HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE);
			response.setContentType(MediaType.APPLICATION_JSON_VALUE);
			response.getWriter().write(json.writeValueAsString(new ApiError(413, "The request is too large", null)));
			return;
		}
		chain.doFilter(new Limited(request), response);
	}

	/** Counts what is really read, because a request does not have to announce its length. */
	private static class Limited extends HttpServletRequestWrapper {

		private ServletInputStream stream;

		Limited(HttpServletRequest request) {
			super(request);
		}

		@Override
		public ServletInputStream getInputStream() throws IOException {
			if (stream == null) {
				stream = new LimitedStream(super.getInputStream());
			}
			return stream;
		}

	}

	private static class LimitedStream extends ServletInputStream {

		private final ServletInputStream source;
		private long count;

		LimitedStream(ServletInputStream source) {
			this.source = source;
		}

		private int counted(int bytes) throws IOException {
			count += Math.max(bytes, 0);
			if (count > MAX_BYTES) {
				throw new IOException("The request is too large");
			}
			return bytes;
		}

		@Override
		public int read() throws IOException {
			int value = source.read();
			counted(value < 0 ? 0 : 1);
			return value;
		}

		@Override
		public int read(byte[] buffer, int offset, int length) throws IOException {
			return counted(source.read(buffer, offset, length));
		}

		@Override
		public int available() throws IOException {
			return source.available();
		}

		@Override
		public boolean isFinished() {
			return source.isFinished();
		}

		@Override
		public boolean isReady() {
			return source.isReady();
		}

		@Override
		public void setReadListener(ReadListener listener) {
			source.setReadListener(listener);
		}

	}

}
