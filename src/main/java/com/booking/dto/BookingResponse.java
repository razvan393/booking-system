package com.booking.dto;

import com.booking.domain.BookingStatus;
import java.math.BigDecimal;
import java.time.Instant;

public record BookingResponse(
        Long id,
        Long customerId,
        Long providerId,
        Long serviceId,
        Long staffId,
        String serviceName,
        int durationMinutes,
        BigDecimal totalPrice,
        String currency,
        Instant startsAt,
        Instant endsAt,
        BookingStatus status,
        String notes,
        Instant createdAt) {
}
