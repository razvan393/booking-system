package com.booking.service;

import com.booking.domain.Booking;
import com.booking.domain.BookingStatus;
import com.booking.domain.Provider;
import com.booking.domain.ProviderStaff;
import com.booking.domain.ServiceOffering;
import com.booking.dto.AvailabilityResponse;
import com.booking.dto.SlotResponse;
import com.booking.exception.ResourceNotFoundException;
import com.booking.repository.BookingRepository;
import com.booking.repository.ProviderRepository;
import com.booking.repository.ProviderStaffRepository;
import com.booking.repository.ServiceOfferingRepository;
import com.booking.repository.TimeOffRepository;
import com.booking.repository.WorkingHoursRepository;
import com.booking.service.SlotCalculator.Interval;
import com.booking.service.SlotCalculator.Slot;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Finds free slots for a service on one day.
 * A slot is free when it fits in the provider's working hours, doesn't touch time off,
 * starts in the future, and at least one staff member has no PENDING/CONFIRMED booking overlapping it.
 */
@Service
public class AvailabilityService {

    /** Candidate start times are this far apart, starting at each working-hours window start. */
    static final Duration SLOT_STEP = Duration.ofMinutes(15);

    static final List<BookingStatus> BLOCKING_STATUSES = Arrays.stream(BookingStatus.values())
            .filter(BookingStatus::blocksSlot)
            .toList();

    private final ProviderRepository providers;
    private final ServiceOfferingRepository services;
    private final ProviderStaffRepository staffMembers;
    private final WorkingHoursRepository workingHours;
    private final TimeOffRepository timeOff;
    private final BookingRepository bookings;
    private final Clock clock;

    public AvailabilityService(ProviderRepository providers, ServiceOfferingRepository services,
                               ProviderStaffRepository staffMembers, WorkingHoursRepository workingHours,
                               TimeOffRepository timeOff, BookingRepository bookings, Clock clock) {
        this.providers = providers;
        this.services = services;
        this.staffMembers = staffMembers;
        this.workingHours = workingHours;
        this.timeOff = timeOff;
        this.bookings = bookings;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public AvailabilityResponse getAvailability(Long providerId, Long serviceId, LocalDate date, Long staffId) {
        Provider provider = providers.findByIdAndActiveTrue(providerId)
                .orElseThrow(() -> new ResourceNotFoundException("Provider", providerId));
        ServiceOffering service = services.findByIdAndProviderId(serviceId, providerId)
                .filter(ServiceOffering::isActive)
                .orElseThrow(() -> new ResourceNotFoundException("Service", serviceId));

        List<SlotResponse> slots = findSlots(provider, service, date, staffId).stream()
                .map(slot -> new SlotResponse(slot.startsAt(), slot.endsAt(), slot.staffIds()))
                .toList();
        return new AvailabilityResponse(providerId, serviceId, date, provider.getTimezone(), slots);
    }

    /**
     * @param date    calendar day in the provider's timezone
     * @param staffId only consider this staff member, or null for all of the provider's staff
     */
    @Transactional(readOnly = true)
    public List<Slot> findSlots(Provider provider, ServiceOffering service, LocalDate date, Long staffId) {
        Long providerId = provider.getId();
        ZoneId zone = provider.getZoneId();
        Instant dayStart = date.atStartOfDay(zone).toInstant();
        Instant dayEnd = date.plusDays(1).atStartOfDay(zone).toInstant();

        List<ProviderStaff> staff = staffMembers.findByProviderId(providerId);
        if (staffId != null) {
            staff = staff.stream().filter(s -> s.getId().equals(staffId)).toList();
            if (staff.isEmpty()) {
                throw new ResourceNotFoundException("Staff", staffId);
            }
        }

        // Local opening hours → instants for that day (atZone handles DST changes).
        List<Interval> windows = workingHours
                .findByProviderIdAndDayOfWeekOrderByStartTimeAsc(providerId, date.getDayOfWeek()).stream()
                .map(wh -> new Interval(
                        date.atTime(wh.getStartTime()).atZone(zone).toInstant(),
                        date.atTime(wh.getEndTime()).atZone(zone).toInstant()))
                .toList();

        List<Interval> closures = timeOff.findOverlapping(providerId, dayStart, dayEnd).stream()
                .map(t -> new Interval(t.getStartsAt(), t.getEndsAt()))
                .toList();

        Map<Long, List<Interval>> busyByStaff = new TreeMap<>();
        staff.forEach(s -> busyByStaff.put(s.getId(), new ArrayList<>()));
        for (Booking b : bookings.findOverlapping(providerId, dayStart, dayEnd, BLOCKING_STATUSES)) {
            List<Interval> busy = busyByStaff.get(b.getStaff().getId());
            if (busy != null) {
                busy.add(new Interval(b.getStartsAt(), b.getEndsAt()));
            }
        }

        return SlotCalculator.calculate(windows, closures, busyByStaff,
                Duration.ofMinutes(service.getDurationMinutes()), SLOT_STEP, clock.instant());
    }
}
