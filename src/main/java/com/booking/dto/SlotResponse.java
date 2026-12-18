package com.booking.dto;

import java.time.Instant;
import java.util.List;

/** One bookable start time and the staff members free for the whole service duration. */
public record SlotResponse(Instant startsAt, Instant endsAt, List<Long> staffIds) {
}
