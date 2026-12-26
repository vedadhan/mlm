package com.ayuvexa.backend.mock;

import java.util.Map;

/**
 * How {@code routes.json} says to answer one endpoint.
 * @param data the file in {@code mock/data}
 * @param part takes one list out of an object; may be a path variable such as {@code {kind}}
 * @param id the path variable that picks one row of a list
 * @param key the field that variable is compared with; "id" if missing
 * @param date the field that {@code from} and {@code to} look at
 * @param rename request names that have another name in the reply
 * @param into the object inside the reply that takes the request's fields
 * @param echo false if the reply does not repeat what was sent
 * @param toggle a field to switch over
 * @param set fields with a fixed value; may contain path variables
 * @param choose other files, by the request's {@code paymentMethod}
 * @param tree "tree" or "levels": built from the list of members
 * @param list true if a change answers with the whole list
 * @param file sent as it is, for pictures and documents
 */
record Route(String data, String part, String id, String key, String date, Map<String, String> rename, String into,
		Boolean echo, String toggle, Map<String, Object> set, Map<String, String> choose, String tree, Boolean list,
		String file) {

	String keyField() {
		return key == null ? "id" : key;
	}

	String renamed(String field) {
		return rename == null ? field : rename.getOrDefault(field, field);
	}

}
