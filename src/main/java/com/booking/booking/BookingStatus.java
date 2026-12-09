package com.booking.booking;

public enum BookingStatus {
    PENDING,
    CONFIRMED,
    CANCELLED,
    COMPLETED,
    EXPIRED;

    /** Statuses that occupy the provider's calendar (see prevent_staff_booking_overlap constraint). */
    public boolean blocksSlot() {
        return this == PENDING || this == CONFIRMED;
    }
}
