package com.ayuvexa.backend.mock;

import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import org.springframework.http.ResponseEntity;
import org.springframework.web.method.HandlerMethod;
import tools.jackson.databind.JsonNode;

/** Checks that a sample has exactly the fields of a record, down to the last level. */
final class Shapes {

	/** Endpoints declared as Object, because a repeated request gets the stored reply. */
	private static final Map<String, String> STORED_REPLIES = Map.of(
			"POST /members/{memberId}/activations", "activation.Activation",
			"POST /members/{memberId}/conversions", "wallet.Transfers$Conversion",
			"POST /members/{memberId}/fund-requests", "wallet.FundRequests$FundRequest",
			"POST /members/{memberId}/transfers", "wallet.Transfers$Transfer",
			"POST /members/{memberId}/withdrawals", "wallet.Withdrawals$Withdrawal",
			"POST /admin/payouts/release", "payout.Payouts$Released",
			"POST /admin/incomes/bonanza", "compensation.Income");

	private Shapes() {
	}

	static Type replyOf(HandlerMethod method, String endpoint) {
		Type type = method.getMethod().getGenericReturnType();
		if (type instanceof ParameterizedType generic && generic.getRawType() == ResponseEntity.class) {
			return generic.getActualTypeArguments()[0];
		}
		if (type != Object.class) {
			return type;
		}
		try {
			return Class.forName("com.ayuvexa.backend." + STORED_REPLIES.get(endpoint));
		}
		catch (ClassNotFoundException ex) {
			throw new IllegalStateException(endpoint, ex);
		}
	}

	static void compare(String where, JsonNode value, Type type, Collection<String> problems) {
		if (value.isNull()) {
			return;
		}
		if (value.isArray()) {
			Type element = type instanceof ParameterizedType generic ? generic.getActualTypeArguments()[0] : type;
			value.forEach(row -> compare(where + "[]", row, element, problems));
			return;
		}
		if (type instanceof ParameterizedType generic && generic.getRawType() == Map.class) {
			value.forEach(row -> compare(where + "{}", row, generic.getActualTypeArguments()[1], problems));
			return;
		}
		if (!(type instanceof Class<?> record) || !record.isRecord()) {
			return; // a plain value, or a list of mixed records
		}
		if (!value.isObject()) {
			problems.add(where + ": should be an object");
			return;
		}
		List<String> known = new ArrayList<>();
		fields(record, false).forEach(field -> {
			known.add(field.name());
			if (value.has(field.name())) {
				compare(where + "." + field.name(), value.get(field.name()), field.type(), problems);
			}
			else if (!field.optional()) {
				problems.add(where + "." + field.name() + ": missing");
			}
		});
		value.propertyNames().stream().filter(name -> !known.contains(name)).forEach(name -> problems.add(where + "." + name + ": unknown"));
	}

	private record Field(String name, Type type, boolean optional) {
	}

	private static List<Field> fields(Class<?> record, boolean optional) {
		boolean allOptional = optional || skipsNull(record.getAnnotation(JsonInclude.class));
		return Arrays.stream(record.getRecordComponents()).flatMap(component -> {
			if (annotation(component, JsonUnwrapped.class) != null) {
				return fields(component.getType(), false).stream();
			}
			JsonProperty name = annotation(component, JsonProperty.class);
			return List.of(new Field(name == null ? component.getName() : name.value(), component.getGenericType(),
					allOptional || skipsNull(annotation(component, JsonInclude.class)))).stream();
		}).toList();
	}

	private static boolean skipsNull(JsonInclude include) {
		return include != null && include.value() == JsonInclude.Include.NON_NULL;
	}

	/** Jackson's annotations are kept on the field, not on the component itself. */
	private static <A extends java.lang.annotation.Annotation> A annotation(RecordComponent component, Class<A> type) {
		try {
			return component.getDeclaringRecord().getDeclaredField(component.getName()).getAnnotation(type);
		}
		catch (NoSuchFieldException ex) {
			throw new IllegalStateException(ex);
		}
	}

}
