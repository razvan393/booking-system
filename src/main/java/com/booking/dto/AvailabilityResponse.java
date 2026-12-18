package com.booking.dto;

import java.time.LocalDate;
import java.util.List;

/** {@code date} is a calendar day in the provider's {@code timezone}. */
public record AvailabilityResponse(Long providerId, Long serviceId, LocalDate date, String timezone,
                                   List<SlotResponse> slots) {
}
