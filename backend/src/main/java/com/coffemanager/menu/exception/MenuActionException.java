package com.coffemanager.menu.exception;

import org.springframework.http.HttpStatus;

import com.coffemanager.common.ApiException;

public class MenuActionException extends ApiException {

	public MenuActionException(HttpStatus status, String errorCode) {
		super(status, errorCode);
	}
}
