package com.booking.dto;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;

/**
 * {@code startsAt} must be a slot start returned by the availability endpoint.
 * {@code staffId} is optional: without it, any free staff member is assigned.
 */
public record CreateBookingRequest(
        @NotNull Long serviceId,
        Long staffId,
        @NotNull @Future Instant startsAt,
        @Size(max = 1000) String notes) {
}
