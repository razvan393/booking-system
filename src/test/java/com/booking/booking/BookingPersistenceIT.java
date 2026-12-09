package com.booking.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.booking.catalog.ServiceOffering;
import com.booking.catalog.ServiceOfferingRepository;
import com.booking.provider.Provider;
import com.booking.provider.ProviderRepository;
import com.booking.provider.ProviderStaff;
import com.booking.provider.ProviderStaffRepository;
import com.booking.provider.StaffRole;
import com.booking.provider.WorkingHours;
import com.booking.provider.WorkingHoursRepository;
import com.booking.user.User;
import com.booking.user.UserRepository;
import com.booking.user.UserRole;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.dao.DataIntegrityViolationException;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("its")
class BookingPersistenceIT {

    private static final Instant TEN_AM = Instant.parse("2027-01-04T08:00:00Z");

    @Autowired UserRepository users;
    @Autowired ProviderRepository providers;
    @Autowired ProviderStaffRepository staffMembers;
    @Autowired ServiceOfferingRepository services;
    @Autowired WorkingHoursRepository workingHours;
    @Autowired BookingRepository bookings;

    private User customer;
    private Provider salon;
    private ServiceOffering haircut;
    private ProviderStaff ana;
    private ProviderStaff mihai;

    @BeforeEach
    void setUp() {
        User owner = provider("owner@example.com", "Ana");
        User employee = provider("mihai@example.com", "Mihai");
        customer = users.save(new User("customer@example.com", "hash", "Ion", "Ionescu"));

        salon = providers.save(new Provider(owner, "Salon"));
        ana = staffMembers.save(new ProviderStaff(salon, owner, StaffRole.OWNER));
        mihai = staffMembers.save(new ProviderStaff(salon, employee, StaffRole.STAFF));
        haircut = services.save(new ServiceOffering(salon, "Haircut", 60, new BigDecimal("80.00"), "RON"));
    }

    @Test
    void savesBookingWithServiceSnapshot() {
        Booking saved = bookings.saveAndFlush(new Booking(customer, haircut, ana, TEN_AM));

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getEndsAt()).isEqualTo(TEN_AM.plusSeconds(3600));
        assertThat(saved.getServiceName()).isEqualTo("Haircut");
        assertThat(saved.getStatus()).isEqualTo(BookingStatus.PENDING);
        assertThat(saved.getStaff()).isEqualTo(ana);
        assertThat(saved.getCreatedAt()).isNotNull();
    }

    @Test
    void rejectsOverlappingActiveBookingForSameStaff() {
        bookings.saveAndFlush(new Booking(customer, haircut, ana, TEN_AM));

        assertThatThrownBy(() -> bookings.saveAndFlush(new Booking(customer, haircut, ana, TEN_AM.plusSeconds(1800))))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("prevent_staff_booking_overlap");
    }

    @Test
    void allowsParallelBookingsForDifferentStaff() {
        bookings.saveAndFlush(new Booking(customer, haircut, ana, TEN_AM));

        Booking parallel = bookings.saveAndFlush(new Booking(customer, haircut, mihai, TEN_AM));

        assertThat(parallel.getId()).isNotNull();
        assertThat(bookings.findOverlappingForStaff(mihai.getId(), TEN_AM, TEN_AM.plusSeconds(3600),
                java.util.List.of(BookingStatus.PENDING))).containsExactly(parallel);
    }

    @Test
    void allowsAdjacentBooking() {
        bookings.saveAndFlush(new Booking(customer, haircut, ana, TEN_AM));

        Booking next = bookings.saveAndFlush(new Booking(customer, haircut, ana, TEN_AM.plusSeconds(3600)));

        assertThat(next.getId()).isNotNull();
    }

    @Test
    void cancelledBookingFreesSlot() {
        Booking first = bookings.saveAndFlush(new Booking(customer, haircut, ana, TEN_AM));
        first.setStatus(BookingStatus.CANCELLED);
        bookings.saveAndFlush(first);

        Booking replacement = bookings.saveAndFlush(new Booking(customer, haircut, ana, TEN_AM));

        assertThat(replacement.getId()).isNotNull();
    }

    @Test
    void rejectsStaffFromAnotherProvider() {
        User otherOwner = provider("other@example.com", "Dan");
        Provider otherSalon = providers.save(new Provider(otherOwner, "Other"));
        ProviderStaff outsider = staffMembers.save(new ProviderStaff(otherSalon, otherOwner, StaffRole.OWNER));

        assertThatThrownBy(() -> new Booking(customer, haircut, outsider, TEN_AM))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void storesDayOfWeekAsIsoNumber() {
        workingHours.saveAndFlush(new WorkingHours(salon, DayOfWeek.SUNDAY, LocalTime.of(9, 0), LocalTime.of(17, 0)));

        assertThat(workingHours.findByProviderIdAndDayOfWeekOrderByStartTimeAsc(salon.getId(), DayOfWeek.SUNDAY))
                .hasSize(1);
    }

    private User provider(String email, String firstName) {
        User user = new User(email, "hash", firstName, "Pop");
        user.setRole(UserRole.PROVIDER);
        return users.save(user);
    }
}
