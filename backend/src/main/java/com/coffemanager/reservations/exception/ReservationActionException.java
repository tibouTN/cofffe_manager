package com.coffemanager.reservations.exception;

import org.springframework.http.HttpStatus;

import com.coffemanager.common.ApiException;

public class ReservationActionException extends ApiException {

	public ReservationActionException(HttpStatus status, String errorCode) {
		super(status, errorCode);
	}
}
