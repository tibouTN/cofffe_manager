package com.coffemanager.auth;

public class InvalidTokenException extends RuntimeException {

	public InvalidTokenException() {
		super("Invalid or expired token");
	}
}
