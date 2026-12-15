package com.coffemanager.auth.exception;

import org.springframework.http.HttpStatus;

import com.coffemanager.common.ApiException;

public class AdminUserActionException extends ApiException {

	public AdminUserActionException(HttpStatus status, String errorCode) {
		super(status, errorCode);
	}
}
