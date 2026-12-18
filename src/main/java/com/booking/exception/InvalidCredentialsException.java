package com.booking.exception;

/** Wrong email or password. Same message for both, so callers can't probe which emails exist. Maps to 401. */
public class InvalidCredentialsException extends RuntimeException {

    public InvalidCredentialsException() {
        super("Invalid email or password.");
    }
}
