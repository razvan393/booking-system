package com.booking.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.booking.exception.InvalidBookingStatusException;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.test.util.ReflectionTestUtils;

class BookingTest {

    private static final Instant TEN_AM = Instant.parse("2027-01-04T08:00:00Z");

    @Test
    void newBooking_shouldBePendingWithServiceSnapshotAndEndTime() {
        Booking booking = booking();

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.PENDING);
        assertThat(booking.getServiceName()).isEqualTo("Haircut");
        assertThat(booking.getTotalPrice()).isEqualByComparingTo("80.00");
        assertThat(booking.getEndsAt()).isEqualTo(TEN_AM.plusSeconds(3600));
    }

    @Test
    void confirm_withPending_shouldBecomeConfirmed() {
        Booking booking = booking();

        booking.confirm();

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
    }

    @ParameterizedTest
    @EnumSource(value = BookingStatus.class, names = "PENDING", mode = EnumSource.Mode.EXCLUDE)
    void confirm_withNonPending_shouldThrowAndKeepStatus(BookingStatus status) {
        Booking booking = booking();
        booking.setStatus(status);

        assertThatThrownBy(booking::confirm)
                .isInstanceOf(InvalidBookingStatusException.class)
                .hasMessageContaining(status.name());
        assertThat(booking.getStatus()).isEqualTo(status);
    }

    @ParameterizedTest
    @EnumSource(value = BookingStatus.class, names = {"PENDING", "CONFIRMED"})
    void cancel_withActiveStatus_shouldBecomeCancelled(BookingStatus status) {
        Booking booking = booking();
        booking.setStatus(status);

        booking.cancel();

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CANCELLED);
    }

    @ParameterizedTest
    @EnumSource(value = BookingStatus.class, names = {"CANCELLED", "COMPLETED", "EXPIRED"})
    void cancel_withFinishedStatus_shouldThrowAndKeepStatus(BookingStatus status) {
        Booking booking = booking();
        booking.setStatus(status);

        assertThatThrownBy(booking::cancel).isInstanceOf(InvalidBookingStatusException.class);
        assertThat(booking.getStatus()).isEqualTo(status);
    }

    private static Booking booking() {
        User owner = new User("owner@example.com", "hash", "Ana", "Pop");
        Provider provider = new Provider(owner, "Salon");
        ReflectionTestUtils.setField(provider, "id", 1L);
        ServiceOffering haircut = new ServiceOffering(provider, "Haircut", 60, new BigDecimal("80.00"), "RON");
        ProviderStaff staff = new ProviderStaff(provider, owner, StaffRole.OWNER);
        User customer = new User("customer@example.com", "hash", "Ion", "Ionescu");
        return new Booking(customer, haircut, staff, TEN_AM);
    }
}
