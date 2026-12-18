package com.booking.mapper;

import com.booking.domain.Booking;
import com.booking.dto.BookingResponse;
import org.springframework.stereotype.Component;

@Component
public class BookingMapper {

    /**
     * Uses only ids of related entities: calling getId() on a lazy proxy doesn't hit the database.
     * Name, duration and price come from the snapshot taken at booking time.
     */
    public BookingResponse toResponse(Booking booking) {
        return new BookingResponse(
                booking.getId(),
                booking.getCustomer().getId(),
                booking.getProvider().getId(),
                booking.getService().getId(),
                booking.getStaff().getId(),
                booking.getServiceName(),
                booking.getServiceDurationMinutes(),
                booking.getTotalPrice(),
                booking.getCurrency(),
                booking.getStartsAt(),
                booking.getEndsAt(),
                booking.getStatus(),
                booking.getNotes(),
                booking.getCreatedAt()
        );
    }
}
