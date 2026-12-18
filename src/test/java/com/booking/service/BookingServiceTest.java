package com.booking.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.booking.domain.Booking;
import com.booking.domain.BookingStatus;
import com.booking.domain.BookingStatusHistory;
import com.booking.domain.Provider;
import com.booking.domain.ProviderStaff;
import com.booking.domain.ServiceOffering;
import com.booking.domain.StaffRole;
import com.booking.domain.User;
import com.booking.domain.UserRole;
import com.booking.dto.BookingResponse;
import com.booking.dto.CreateBookingRequest;
import com.booking.exception.ConflictException;
import com.booking.exception.ForbiddenException;
import com.booking.exception.InvalidBookingStatusException;
import com.booking.exception.ResourceNotFoundException;
import com.booking.mapper.BookingMapper;
import com.booking.repository.BookingRepository;
import com.booking.repository.BookingStatusHistoryRepository;
import com.booking.repository.ProviderRepository;
import com.booking.repository.ProviderStaffRepository;
import com.booking.repository.ServiceOfferingRepository;
import com.booking.repository.UserRepository;
import com.booking.service.SlotCalculator.Slot;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class BookingServiceTest {

    /** 10:00 in Europe/Bucharest (UTC+2 in winter). */
    private static final Instant TEN_AM = Instant.parse("2027-01-04T08:00:00Z");
    private static final LocalDate DAY = LocalDate.of(2027, 1, 4);

    @Mock BookingRepository bookings;
    @Mock BookingStatusHistoryRepository history;
    @Mock UserRepository users;
    @Mock ProviderRepository providers;
    @Mock ProviderStaffRepository staffMembers;
    @Mock ServiceOfferingRepository services;
    @Mock AvailabilityService availability;

    private BookingService bookingService;

    private User owner;
    private User employee;
    private User customer;
    private User stranger;
    private Provider salon;
    private ServiceOffering haircut;
    private ProviderStaff ownerStaff;

    @BeforeEach
    void setUp() {
        bookingService = new BookingService(bookings, history, users, providers, staffMembers, services,
                availability, new BookingMapper());

        owner = user(1L, "owner@example.com");
        employee = user(2L, "mihai@example.com");
        customer = user(3L, "customer@example.com");
        stranger = user(4L, "stranger@example.com");

        salon = new Provider(owner, "Salon");
        ReflectionTestUtils.setField(salon, "id", 10L);
        haircut = new ServiceOffering(salon, "Haircut", 60, new BigDecimal("80.00"), "RON");
        ReflectionTestUtils.setField(haircut, "id", 20L);
        ownerStaff = new ProviderStaff(salon, owner, StaffRole.OWNER);
        ReflectionTestUtils.setField(ownerStaff, "id", 30L);
    }

    // ---------- create ----------

    @Test
    void create_withFreeSlot_shouldSavePendingBookingAndHistory() {
        stubCreatePrerequisites();
        when(availability.findSlots(salon, haircut, DAY, null))
                .thenReturn(List.of(new Slot(TEN_AM, TEN_AM.plusSeconds(3600), List.of(30L))));
        when(staffMembers.findById(30L)).thenReturn(Optional.of(ownerStaff));
        when(bookings.saveAndFlush(any(Booking.class))).thenAnswer(inv -> withId(inv.getArgument(0), 100L));

        BookingResponse response = bookingService.create(3L,
                new CreateBookingRequest(20L, null, TEN_AM, "First visit"));

        assertThat(response.id()).isEqualTo(100L);
        assertThat(response.status()).isEqualTo(BookingStatus.PENDING);
        assertThat(response.customerId()).isEqualTo(3L);
        assertThat(response.staffId()).isEqualTo(30L);
        assertThat(response.notes()).isEqualTo("First visit");

        ArgumentCaptor<BookingStatusHistory> captor = ArgumentCaptor.forClass(BookingStatusHistory.class);
        verify(history).save(captor.capture());
        assertThat(captor.getValue().getOldStatus()).isNull();
        assertThat(captor.getValue().getNewStatus()).isEqualTo(BookingStatus.PENDING);
        assertThat(captor.getValue().getChangedBy()).isSameAs(customer);
    }

    @Test
    void create_withTimeNotOffered_shouldThrowConflictAndNotSave() {
        stubCreatePrerequisites();
        when(availability.findSlots(salon, haircut, DAY, null))
                .thenReturn(List.of(new Slot(TEN_AM.plusSeconds(3600), TEN_AM.plusSeconds(7200), List.of(30L))));

        assertThatThrownBy(() -> bookingService.create(3L, new CreateBookingRequest(20L, null, TEN_AM, null)))
                .isInstanceOf(ConflictException.class);
        verify(bookings, never()).saveAndFlush(any());
    }

    @Test
    void create_whenDatabaseRejectsOverlap_shouldThrowConflict() {
        stubCreatePrerequisites();
        when(availability.findSlots(salon, haircut, DAY, null))
                .thenReturn(List.of(new Slot(TEN_AM, TEN_AM.plusSeconds(3600), List.of(30L))));
        when(staffMembers.findById(30L)).thenReturn(Optional.of(ownerStaff));
        when(bookings.saveAndFlush(any(Booking.class)))
                .thenThrow(new DataIntegrityViolationException("prevent_staff_booking_overlap"));

        assertThatThrownBy(() -> bookingService.create(3L, new CreateBookingRequest(20L, null, TEN_AM, null)))
                .isInstanceOf(ConflictException.class);
        verify(history, never()).save(any());
    }

    @Test
    void create_withInactiveService_shouldThrowNotFound() {
        haircut.setActive(false);
        when(users.findById(3L)).thenReturn(Optional.of(customer));
        when(services.findById(20L)).thenReturn(Optional.of(haircut));

        assertThatThrownBy(() -> bookingService.create(3L, new CreateBookingRequest(20L, null, TEN_AM, null)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void create_withRequestedStaff_shouldPassItToAvailability() {
        stubCreatePrerequisites();
        when(availability.findSlots(salon, haircut, DAY, 30L))
                .thenReturn(List.of(new Slot(TEN_AM, TEN_AM.plusSeconds(3600), List.of(30L))));
        when(staffMembers.findById(30L)).thenReturn(Optional.of(ownerStaff));
        when(bookings.saveAndFlush(any(Booking.class))).thenAnswer(inv -> withId(inv.getArgument(0), 100L));

        assertThat(bookingService.create(3L, new CreateBookingRequest(20L, 30L, TEN_AM, null)).staffId())
                .isEqualTo(30L);
    }

    // ---------- get ----------

    @Test
    void get_byCustomer_shouldReturnBooking() {
        stubBooking(pendingBooking(), customer);

        assertThat(bookingService.get(100L, 3L).id()).isEqualTo(100L);
    }

    @Test
    void get_byStaffOfProvider_shouldReturnBooking() {
        stubBooking(pendingBooking(), employee);
        when(staffMembers.existsByProviderIdAndUserId(10L, 2L)).thenReturn(true);

        assertThat(bookingService.get(100L, 2L).id()).isEqualTo(100L);
    }

    @Test
    void get_byAdmin_shouldReturnBooking() {
        stranger.setRole(UserRole.ADMIN);
        stubBooking(pendingBooking(), stranger);

        assertThat(bookingService.get(100L, 4L).id()).isEqualTo(100L);
    }

    @Test
    void get_byUnrelatedUser_shouldThrowForbidden() {
        stubBooking(pendingBooking(), stranger);

        assertThatThrownBy(() -> bookingService.get(100L, 4L)).isInstanceOf(ForbiddenException.class);
    }

    @Test
    void get_withUnknownBooking_shouldThrowNotFound() {
        when(bookings.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> bookingService.get(999L, 3L)).isInstanceOf(ResourceNotFoundException.class);
    }

    // ---------- cancel ----------

    @Test
    void cancel_byCustomer_shouldCancelAndRecordReason() {
        Booking booking = pendingBooking();
        stubBooking(booking, customer);

        BookingResponse response = bookingService.cancel(100L, 3L, "Can't make it");

        assertThat(response.status()).isEqualTo(BookingStatus.CANCELLED);
        ArgumentCaptor<BookingStatusHistory> captor = ArgumentCaptor.forClass(BookingStatusHistory.class);
        verify(history).save(captor.capture());
        assertThat(captor.getValue().getOldStatus()).isEqualTo(BookingStatus.PENDING);
        assertThat(captor.getValue().getNewStatus()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(captor.getValue().getReason()).isEqualTo("Can't make it");
    }

    @Test
    void cancel_byProviderOwner_shouldCancel() {
        stubBooking(pendingBooking(), owner);

        assertThat(bookingService.cancel(100L, 1L, null).status()).isEqualTo(BookingStatus.CANCELLED);
    }

    @Test
    void cancel_byUnrelatedUser_shouldThrowForbiddenAndKeepStatus() {
        Booking booking = pendingBooking();
        stubBooking(booking, stranger);

        assertThatThrownBy(() -> bookingService.cancel(100L, 4L, null)).isInstanceOf(ForbiddenException.class);
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.PENDING);
    }

    @Test
    void cancel_alreadyCancelled_shouldThrowAndNotRecordHistory() {
        Booking booking = pendingBooking();
        booking.setStatus(BookingStatus.CANCELLED);
        stubBooking(booking, customer);

        assertThatThrownBy(() -> bookingService.cancel(100L, 3L, null))
                .isInstanceOf(InvalidBookingStatusException.class);
        verify(history, never()).save(any());
    }

    // ---------- confirm ----------

    @Test
    void confirm_byProviderOwner_shouldConfirm() {
        stubBooking(pendingBooking(), owner);

        assertThat(bookingService.confirm(100L, 1L).status()).isEqualTo(BookingStatus.CONFIRMED);
        verify(history).save(any(BookingStatusHistory.class));
    }

    @Test
    void confirm_byCustomer_shouldThrowForbidden() {
        stubBooking(pendingBooking(), customer);
        when(staffMembers.existsByProviderIdAndUserId(10L, 3L)).thenReturn(false);

        assertThatThrownBy(() -> bookingService.confirm(100L, 3L)).isInstanceOf(ForbiddenException.class);
    }

    // ---------- provider bookings ----------

    @Test
    void getProviderBookings_byOwner_shouldReturnAll() {
        when(providers.findById(10L)).thenReturn(Optional.of(salon));
        when(users.findById(1L)).thenReturn(Optional.of(owner));
        when(bookings.findByProviderIdOrderByStartsAtAsc(10L)).thenReturn(List.of(pendingBooking()));

        assertThat(bookingService.getProviderBookings(10L, 1L, null)).hasSize(1);
    }

    @Test
    void getProviderBookings_withStatus_shouldFilter() {
        when(providers.findById(10L)).thenReturn(Optional.of(salon));
        when(users.findById(1L)).thenReturn(Optional.of(owner));
        when(bookings.findByProviderIdAndStatusOrderByStartsAtAsc(10L, BookingStatus.CONFIRMED))
                .thenReturn(List.of());

        assertThat(bookingService.getProviderBookings(10L, 1L, BookingStatus.CONFIRMED)).isEmpty();
        verify(bookings, never()).findByProviderIdOrderByStartsAtAsc(eq(10L));
    }

    @Test
    void getProviderBookings_byCustomer_shouldThrowForbidden() {
        when(providers.findById(10L)).thenReturn(Optional.of(salon));
        when(users.findById(3L)).thenReturn(Optional.of(customer));

        assertThatThrownBy(() -> bookingService.getProviderBookings(10L, 3L, null))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void getProviderBookings_withUnknownProvider_shouldThrowNotFound() {
        when(providers.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> bookingService.getProviderBookings(99L, 1L, null))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    // ---------- helpers ----------

    private void stubCreatePrerequisites() {
        when(users.findById(3L)).thenReturn(Optional.of(customer));
        when(services.findById(20L)).thenReturn(Optional.of(haircut));
    }

    private void stubBooking(Booking booking, User caller) {
        when(bookings.findById(100L)).thenReturn(Optional.of(booking));
        when(users.findById(caller.getId())).thenReturn(Optional.of(caller));
    }

    private Booking pendingBooking() {
        return withId(new Booking(customer, haircut, ownerStaff, TEN_AM), 100L);
    }

    private static Booking withId(Booking booking, Long id) {
        ReflectionTestUtils.setField(booking, "id", id);
        return booking;
    }

    private static User user(Long id, String email) {
        User user = new User(email, "hash", "First", "Last");
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }
}
