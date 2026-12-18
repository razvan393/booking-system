package com.booking.dto;

import jakarta.validation.constraints.Size;

/** Optional body for PATCH /api/bookings/{id}/cancel. */
public record CancelBookingRequest(@Size(max = 500) String reason) {
}
