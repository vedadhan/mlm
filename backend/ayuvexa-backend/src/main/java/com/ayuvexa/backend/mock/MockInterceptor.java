package com.ayuvexa.backend.mock;

import java.io.IOException;
import java.lang.reflect.Parameter;
import java.util.LinkedHashMap;
import java.util.Map;

import com.ayuvexa.backend.common.ListPaging;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.ValueConstants;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.JsonNodeFactory;

/** Answers before the controller is called. Endpoints without a route, such as signing in, stay real. */
class MockInterceptor implements HandlerInterceptor {

	static final String HEADER = "X-Mock-Data";

	private final MockData data;
	private final JsonMapper json;

	MockInterceptor(MockData data, JsonMapper json) {
		this.data = data;
		this.json = json;
	}

	@Override
	public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws IOException {
		if (!(handler instanceof HandlerMethod method)) {
			return true;
		}
		String verb = request.getMethod().equals("HEAD") ? "GET" : request.getMethod();
		Route route = data.route(verb + " " + request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE));
		if (route == null) {
			return true;
		}
		response.setHeader(HEADER, "true");
		if (route.file() != null) {
			response.setContentType(MediaType.IMAGE_PNG_VALUE);
			response.getOutputStream().write(new ClassPathResource("mock/" + route.file()).getContentAsByteArray());
			return false;
		}
		Map<String, String> query = new LinkedHashMap<>();
		request.getParameterMap().forEach((name, values) -> query.put(name, values[0]));
		addDefaults(query, method);
		JsonNode reply = data.reply(route, new MockData.Call(verb, pathVariables(request), query, body(request)));
		if (verb.equals("GET") && reply instanceof ArrayNode rows) {
			response.setHeader(ListPaging.TOTAL, String.valueOf(rows.size()));
			reply = JsonNodeFactory.instance.arrayNode()
				.addAll(ListPaging.page(rows.valueStream().toList(), query.get("page"), query.get("size")));
		}
		ResponseStatus status = method.getMethodAnnotation(ResponseStatus.class);
		response.setStatus(status == null ? HttpStatus.OK.value() : status.code().value());
		response.setContentType(MediaType.APPLICATION_JSON_VALUE);
		response.getOutputStream().write(json.writeValueAsBytes(reply));
		return false;
	}

	/** The controller's own defaults, so that leaving a filter out means the same as with real data. */
	private static void addDefaults(Map<String, String> query, HandlerMethod method) {
		for (Parameter parameter : method.getMethod().getParameters()) {
			RequestParam param = parameter.getAnnotation(RequestParam.class);
			if (param != null && !param.defaultValue().equals(ValueConstants.DEFAULT_NONE)
					&& query.getOrDefault(parameter.getName(), "").isEmpty()) {
				query.put(parameter.getName(), param.defaultValue());
			}
		}
	}

	@SuppressWarnings("unchecked")
	private static Map<String, String> pathVariables(HttpServletRequest request) {
		return (Map<String, String>) request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
	}

	private JsonNode body(HttpServletRequest request) throws IOException {
		String type = request.getContentType();
		if (type == null || !MediaType.parseMediaType(type).isCompatibleWith(MediaType.APPLICATION_JSON)) {
			return JsonNodeFactory.instance.objectNode();
		}
		byte[] content = request.getInputStream().readAllBytes();
		return content.length == 0 ? JsonNodeFactory.instance.objectNode() : json.readTree(content);
	}

}
