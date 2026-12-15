package com.coffemanager.orders.exception;

import org.springframework.http.HttpStatus;

import com.coffemanager.common.ApiException;

public class OrderActionException extends ApiException {

	public OrderActionException(HttpStatus status, String errorCode) {
		super(status, errorCode);
	}
}
