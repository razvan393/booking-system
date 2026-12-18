package com.booking.exception;

import com.booking.domain.BookingStatus;

/** Booking can't move from its current status to the requested one. Maps to 409. */
public class InvalidBookingStatusException extends ConflictException {

    public InvalidBookingStatusException(BookingStatus from, BookingStatus to) {
        super("Booking cannot change from %s to %s.".formatted(from, to));
    }
}
