package com.frcalderon.shiftplanner.store.domain.exception;

public class InvalidStoreException extends RuntimeException {

	private final String field;
	private final String code;

	public InvalidStoreException(String field, String code, String message) {
		super(message);
		this.field = field;
		this.code = code;
	}

	public String field() {
		return field;
	}

	public String code() {
		return code;
	}

}
