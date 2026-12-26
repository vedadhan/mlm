package com.mlm.ecommerce;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** A plain HTTP client, so tests see exactly what the browser would. */
public class Api {

	private static final JsonMapper JSON = JsonMapper.shared();
	private final HttpClient http = HttpClient.newHttpClient();
	private final String base;

	public Api(int port) {
		this.base = "http://localhost:" + port + "/api";
	}

	public record Reply(int status, JsonNode body, HttpResponse<String> raw) {

		public String text(String field) {
			return body.path(field).asString();
		}

	}

	public Reply get(String path, String token) {
		return send("GET", path, null, token);
	}

	public Reply post(String path, String body, String token) {
		return send("POST", path, body, token);
	}

	public Reply send(String method, String path, String body, String token, String... headers) {
		var request = HttpRequest.newBuilder(URI.create(base + path)).header("Content-Type", "application/json")
			.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
		if (token != null) {
			request.header("Authorization", "Bearer " + token);
		}
		if (headers.length > 0) {
			request.headers(headers);
		}
		try {
			var response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
			String text = response.body();
			boolean json = response.headers().firstValue("Content-Type").orElse("").contains("json");
			return new Reply(response.statusCode(), json ? JSON.readTree(text) : JSON.createObjectNode(), response);
		}
		catch (IOException ex) {
			throw new IllegalStateException(ex);
		}
		catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException(ex);
		}
	}

	public Reply login(String userId, String password) {
		return post("/auth/login", "{\"userId\":\"%s\",\"password\":\"%s\"}".formatted(userId, password), null);
	}

	public Reply adminLogin(String username, String password) {
		return post("/auth/admin/login", "{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, password), null);
	}

}
