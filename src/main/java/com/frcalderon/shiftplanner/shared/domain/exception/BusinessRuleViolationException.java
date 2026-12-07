package com.frcalderon.shiftplanner.shared.domain.exception;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

public abstract class BusinessRuleViolationException extends RuntimeException {

	private static final Pattern CODE_FORMAT = Pattern.compile("^[A-Z][A-Z0-9_]*$");
	private static final Set<String> RESERVED_KEYS = Set.of(
			"type", "title", "status", "detail", "instance", "code", "errors");

	private final String code;
	private final Map<String, Object> properties;

	protected BusinessRuleViolationException(String code, String message) {
		this(code, message, null);
	}

	protected BusinessRuleViolationException(String code, String message, Map<String, Object> properties) {
		super(message);
		if (code == null || !CODE_FORMAT.matcher(code).matches()) {
			throw new IllegalArgumentException("code must be UPPER_SNAKE_CASE: " + code);
		}
		Map<String, Object> copy = new LinkedHashMap<>();
		if (properties != null) {
			properties.forEach((key, value) -> {
				if (RESERVED_KEYS.contains(key)) {
					throw new IllegalArgumentException("reserved property name: " + key);
				}
				if (value == null) {
					throw new IllegalArgumentException("null value for property: " + key);
				}
				copy.put(key, value);
			});
		}
		this.code = code;
		this.properties = Collections.unmodifiableMap(copy);
	}

	public String code() {
		return code;
	}

	public Map<String, Object> properties() {
		return properties;
	}

}
