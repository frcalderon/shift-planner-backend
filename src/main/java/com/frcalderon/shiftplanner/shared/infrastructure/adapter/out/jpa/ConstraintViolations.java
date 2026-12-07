package com.frcalderon.shiftplanner.shared.infrastructure.adapter.out.jpa;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;

public final class ConstraintViolations {

	private ConstraintViolations() {
	}

	public static boolean isViolationOf(DataIntegrityViolationException ex, String constraintName) {
		for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
			if (cause instanceof ConstraintViolationException violation
					&& constraintName.equals(violation.getConstraintName())) {
				return true;
			}
		}
		return false;
	}

}
