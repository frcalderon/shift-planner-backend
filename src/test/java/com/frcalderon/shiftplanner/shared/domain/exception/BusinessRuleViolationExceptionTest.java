package com.frcalderon.shiftplanner.shared.domain.exception;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class BusinessRuleViolationExceptionTest {

	private static class Violation extends BusinessRuleViolationException {

		Violation(String code, Map<String, Object> properties) {
			super(code, "message", properties);
		}

	}

	@Test
	void exposesCodeAndProperties() {
		var ex = new Violation("SHIFT_OVERLAP", Map.of("conflictingShiftIds", List.of("a")));

		assertThat(ex.code()).isEqualTo("SHIFT_OVERLAP");
		assertThat(ex.getMessage()).isEqualTo("message");
		assertThat(ex.properties()).containsEntry("conflictingShiftIds", List.of("a"));
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "shift_overlap", "ShiftOverlap", "1_ABC", "_ABC", "SHIFT-OVERLAP", "SHIFT OVERLAP" })
	void rejectsInvalidCode(String code) {
		assertThatThrownBy(() -> new Violation(code, null)).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void rejectsNullCode() {
		assertThatThrownBy(() -> new Violation(null, null)).isInstanceOf(IllegalArgumentException.class);
	}

	@ParameterizedTest
	@ValueSource(strings = { "type", "title", "status", "detail", "instance", "code", "errors" })
	void rejectsReservedPropertyNames(String key) {
		assertThatThrownBy(() -> new Violation("RULE", Map.of(key, "x"))).isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining(key);
	}

	@Test
	void propertiesAreImmutableAndDefensivelyCopied() {
		Map<String, Object> source = new HashMap<>();
		source.put("a", 1);
		var ex = new Violation("RULE", source);
		source.put("b", 2);

		assertThat(ex.properties()).containsOnlyKeys("a");
		assertThatThrownBy(() -> ex.properties().put("c", 3)).isInstanceOf(UnsupportedOperationException.class);
	}

	@Test
	void nullPropertiesBecomeEmptyMap() {
		assertThat(new Violation("RULE", null).properties()).isEmpty();
	}

	@Test
	void rejectsNullPropertyValues() {
		Map<String, Object> props = new HashMap<>();
		props.put("a", null);

		assertThatThrownBy(() -> new Violation("RULE", props)).isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("a");
	}

	@Test
	void preservesPropertyInsertionOrder() {
		Map<String, Object> props = new LinkedHashMap<>();
		props.put("z", 1);
		props.put("a", 2);
		props.put("m", 3);

		assertThat(new Violation("RULE", props).properties().keySet()).containsExactly("z", "a", "m");
	}

}
