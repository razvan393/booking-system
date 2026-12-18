package com.booking.exception;

/** Request is valid but clashes with current state (email taken, slot gone, wrong status). Maps to 409. */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
