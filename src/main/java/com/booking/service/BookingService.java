package com.booking.service;

import com.booking.domain.Booking;
import com.booking.domain.BookingStatus;
import com.booking.domain.BookingStatusHistory;
import com.booking.domain.Provider;
import com.booking.domain.ProviderStaff;
import com.booking.domain.ServiceOffering;
import com.booking.domain.User;
import com.booking.domain.UserRole;
import com.booking.dto.BookingResponse;
import com.booking.dto.CreateBookingRequest;
import com.booking.exception.ConflictException;
import com.booking.exception.ForbiddenException;
import com.booking.exception.ResourceNotFoundException;
import com.booking.mapper.BookingMapper;
import com.booking.repository.BookingRepository;
import com.booking.repository.BookingStatusHistoryRepository;
import com.booking.repository.ProviderRepository;
import com.booking.repository.ProviderStaffRepository;
import com.booking.repository.ServiceOfferingRepository;
import com.booking.repository.UserRepository;
import com.booking.service.SlotCalculator.Slot;
import java.time.LocalDate;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Booking use cases and who may perform them:
 * <ul>
 *   <li>customer of the booking: view, cancel</li>
 *   <li>provider side (owner or staff of the booking's provider): view, cancel, confirm, list provider bookings</li>
 *   <li>ADMIN: everything</li>
 * </ul>
 * Every status change is recorded in booking_status_history.
 */
@Service
public class BookingService {

    private static final String SLOT_TAKEN = "Requested time slot is not available.";

    private final BookingRepository bookings;
    private final BookingStatusHistoryRepository history;
    private final UserRepository users;
    private final ProviderRepository providers;
    private final ProviderStaffRepository staffMembers;
    private final ServiceOfferingRepository services;
    private final AvailabilityService availability;
    private final BookingMapper mapper;

    public BookingService(BookingRepository bookings, BookingStatusHistoryRepository history,
                          UserRepository users, ProviderRepository providers,
                          ProviderStaffRepository staffMembers, ServiceOfferingRepository services,
                          AvailabilityService availability, BookingMapper mapper) {
        this.bookings = bookings;
        this.history = history;
        this.users = users;
        this.providers = providers;
        this.staffMembers = staffMembers;
        this.services = services;
        this.availability = availability;
        this.mapper = mapper;
    }

    @Transactional
    public BookingResponse create(Long customerId, CreateBookingRequest request) {
        User customer = findUser(customerId);
        ServiceOffering service = services.findById(request.serviceId())
                .filter(s -> s.isActive() && s.getProvider().isActive())
                .orElseThrow(() -> new ResourceNotFoundException("Service", request.serviceId()));
        Provider provider = service.getProvider();

        // Book only what the availability endpoint would offer: same rules, one place.
        LocalDate localDate = request.startsAt().atZone(provider.getZoneId()).toLocalDate();
        Slot slot = availability.findSlots(provider, service, localDate, request.staffId()).stream()
                .filter(s -> s.startsAt().equals(request.startsAt()))
                .findFirst()
                .orElseThrow(() -> new ConflictException(SLOT_TAKEN));

        Long staffId = slot.staffIds().getFirst();
        ProviderStaff staff = staffMembers.findById(staffId)
                .orElseThrow(() -> new ResourceNotFoundException("Staff", staffId));

        Booking booking = new Booking(customer, service, staff, request.startsAt());
        booking.setNotes(request.notes());
        try {
            // Flush now so the DB overlap constraint fires here, not at commit.
            // It catches the race where two requests pass the availability check at the same time.
            booking = bookings.saveAndFlush(booking);
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException(SLOT_TAKEN);
        }
        history.save(new BookingStatusHistory(booking, customer, null, booking.getStatus(), null));
        return mapper.toResponse(booking);
    }

    @Transactional(readOnly = true)
    public BookingResponse get(Long bookingId, Long userId) {
        Booking booking = findBooking(bookingId);
        User user = findUser(userId);
        if (!isCustomer(booking, user) && !isProviderSide(booking.getProvider(), user)) {
            throw new ForbiddenException("You cannot view booking %d.".formatted(bookingId));
        }
        return mapper.toResponse(booking);
    }

    @Transactional(readOnly = true)
    public List<BookingResponse> getCustomerBookings(Long customerId) {
        return bookings.findByCustomerIdOrderByStartsAtDesc(customerId).stream()
                .map(mapper::toResponse)
                .toList();
    }

    @Transactional
    public BookingResponse cancel(Long bookingId, Long userId, String reason) {
        Booking booking = findBooking(bookingId);
        User user = findUser(userId);
        if (!isCustomer(booking, user) && !isProviderSide(booking.getProvider(), user)) {
            throw new ForbiddenException("You cannot cancel booking %d.".formatted(bookingId));
        }
        BookingStatus oldStatus = booking.getStatus();
        booking.cancel();
        history.save(new BookingStatusHistory(booking, user, oldStatus, booking.getStatus(), reason));
        return mapper.toResponse(booking);
    }

    @Transactional
    public BookingResponse confirm(Long bookingId, Long userId) {
        Booking booking = findBooking(bookingId);
        User user = findUser(userId);
        if (!isProviderSide(booking.getProvider(), user)) {
            throw new ForbiddenException("Only the provider can confirm booking %d.".formatted(bookingId));
        }
        BookingStatus oldStatus = booking.getStatus();
        booking.confirm();
        history.save(new BookingStatusHistory(booking, user, oldStatus, booking.getStatus(), null));
        return mapper.toResponse(booking);
    }

    /** @param status optional filter */
    @Transactional(readOnly = true)
    public List<BookingResponse> getProviderBookings(Long providerId, Long userId, BookingStatus status) {
        Provider provider = providers.findById(providerId)
                .orElseThrow(() -> new ResourceNotFoundException("Provider", providerId));
        User user = findUser(userId);
        if (!isProviderSide(provider, user)) {
            throw new ForbiddenException("You cannot view bookings of provider %d.".formatted(providerId));
        }
        List<Booking> result = status == null
                ? bookings.findByProviderIdOrderByStartsAtAsc(providerId)
                : bookings.findByProviderIdAndStatusOrderByStartsAtAsc(providerId, status);
        return result.stream().map(mapper::toResponse).toList();
    }

    private boolean isCustomer(Booking booking, User user) {
        return booking.getCustomer().getId().equals(user.getId());
    }

    /** Owner of the provider, one of its staff, or an admin. */
    private boolean isProviderSide(Provider provider, User user) {
        return user.getRole() == UserRole.ADMIN
                || provider.getUser().getId().equals(user.getId())
                || staffMembers.existsByProviderIdAndUserId(provider.getId(), user.getId());
    }

    private Booking findBooking(Long bookingId) {
        return bookings.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking", bookingId));
    }

    private User findUser(Long userId) {
        return users.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", userId));
    }
}
