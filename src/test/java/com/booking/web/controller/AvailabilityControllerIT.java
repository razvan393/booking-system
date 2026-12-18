package com.booking.web.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.booking.domain.Booking;
import com.booking.domain.Provider;
import com.booking.domain.ProviderStaff;
import com.booking.domain.ServiceOffering;
import com.booking.domain.StaffRole;
import com.booking.domain.TimeOff;
import com.booking.domain.User;
import com.booking.domain.WorkingHours;
import com.booking.repository.BookingRepository;
import com.booking.repository.ProviderRepository;
import com.booking.repository.ProviderStaffRepository;
import com.booking.repository.ServiceOfferingRepository;
import com.booking.repository.TimeOffRepository;
import com.booking.repository.UserRepository;
import com.booking.repository.WorkingHoursRepository;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * GET /api/providers/{providerId}/availability. Public: no token needed.
 * Salon opens Mondays 09:00–11:00 Bucharest time; the haircut takes 60 minutes; slots are 15 minutes apart.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("its")
@Transactional
class AvailabilityControllerIT {

    private static final ZoneId BUCHAREST = ZoneId.of("Europe/Bucharest");
    /** A Monday at least a week ahead, so every slot is in the future. */
    private static final LocalDate MONDAY = LocalDate.now(BUCHAREST)
            .with(TemporalAdjusters.next(DayOfWeek.MONDAY)).plusWeeks(1);

    @Autowired MockMvc mockMvc;
    @Autowired UserRepository users;
    @Autowired ProviderRepository providers;
    @Autowired ProviderStaffRepository staffMembers;
    @Autowired ServiceOfferingRepository services;
    @Autowired WorkingHoursRepository workingHours;
    @Autowired TimeOffRepository timeOff;
    @Autowired BookingRepository bookings;

    private Provider salon;
    private ServiceOffering haircut;
    private ProviderStaff ana;
    private ProviderStaff mihai;
    private User customer;

    @BeforeEach
    void setUp() {
        User owner = users.save(new User("ana@salon.example", "hash", "Ana", "Pop"));
        User employee = users.save(new User("mihai@salon.example", "hash", "Mihai", "Popa"));
        customer = users.save(new User("ion@example.com", "hash", "Ion", "Ionescu"));
        salon = providers.save(new Provider(owner, "Salon Ana"));
        ana = staffMembers.save(new ProviderStaff(salon, owner, StaffRole.OWNER));
        mihai = staffMembers.save(new ProviderStaff(salon, employee, StaffRole.STAFF));
        haircut = services.save(new ServiceOffering(salon, "Haircut", 60, new BigDecimal("80.00"), "RON"));
        workingHours.save(new WorkingHours(salon, DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(11, 0)));
    }

    @Test
    void getAvailability_withFreeDay_shouldReturnSlotsWithAllStaff() throws Exception {
        mockMvc.perform(availability(haircut.getId(), MONDAY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.providerId").value(salon.getId()))
                .andExpect(jsonPath("$.serviceId").value(haircut.getId()))
                .andExpect(jsonPath("$.date").value(MONDAY.toString()))
                .andExpect(jsonPath("$.timezone").value("Europe/Bucharest"))
                // 09:00, 09:15, 09:30, 09:45, 10:00
                .andExpect(jsonPath("$.slots.length()").value(5))
                .andExpect(jsonPath("$.slots[0].startsAt").value(local(9, 0).toString()))
                .andExpect(jsonPath("$.slots[0].endsAt").value(local(10, 0).toString()))
                .andExpect(jsonPath("$.slots[0].staffIds.length()").value(2))
                .andExpect(jsonPath("$.slots[4].startsAt").value(local(10, 0).toString()));
    }

    @Test
    void getAvailability_withBooking_shouldRemoveOnlyThatStaffMember() throws Exception {
        bookings.save(new Booking(customer, haircut, ana, local(9, 0)));

        mockMvc.perform(availability(haircut.getId(), MONDAY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slots[0].staffIds.length()").value(1))
                .andExpect(jsonPath("$.slots[0].staffIds[0]").value(mihai.getId()))
                // 10:00 starts when Ana's booking ends, so she is free again.
                .andExpect(jsonPath("$.slots[4].staffIds.length()").value(2));
    }

    @Test
    void getAvailability_withCancelledBooking_shouldIgnoreIt() throws Exception {
        Booking cancelled = new Booking(customer, haircut, ana, local(9, 0));
        cancelled.cancel();
        bookings.save(cancelled);

        mockMvc.perform(availability(haircut.getId(), MONDAY))
                .andExpect(jsonPath("$.slots[0].staffIds.length()").value(2));
    }

    @Test
    void getAvailability_withTimeOff_shouldRemoveOverlappingSlots() throws Exception {
        timeOff.save(new TimeOff(salon, local(8, 0), local(9, 30), "Dentist"));

        mockMvc.perform(availability(haircut.getId(), MONDAY))
                .andExpect(jsonPath("$.slots.length()").value(3))
                .andExpect(jsonPath("$.slots[0].startsAt").value(local(9, 30).toString()));
    }

    @Test
    void getAvailability_withStaffFilter_shouldOnlyConsiderThatStaffMember() throws Exception {
        bookings.save(new Booking(customer, haircut, ana, local(9, 0)));

        mockMvc.perform(availability(haircut.getId(), MONDAY).param("staffId", ana.getId().toString()))
                .andExpect(status().isOk())
                // Only 10:00 is free for Ana.
                .andExpect(jsonPath("$.slots.length()").value(1))
                .andExpect(jsonPath("$.slots[0].startsAt").value(local(10, 0).toString()));
    }

    @Test
    void getAvailability_onClosedDay_shouldReturnNoSlots() throws Exception {
        mockMvc.perform(availability(haircut.getId(), MONDAY.plusDays(1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slots.length()").value(0));
    }

    @Test
    void getAvailability_inThePast_shouldReturnNoSlots() throws Exception {
        LocalDate lastMonday = LocalDate.now(BUCHAREST).with(TemporalAdjusters.previous(DayOfWeek.MONDAY));

        mockMvc.perform(availability(haircut.getId(), lastMonday))
                .andExpect(jsonPath("$.slots.length()").value(0));
    }

    @Test
    void getAvailability_withUnknownProvider_shouldReturnNotFound() throws Exception {
        mockMvc.perform(get("/api/providers/{providerId}/availability", 999_999L)
                        .param("serviceId", haircut.getId().toString())
                        .param("date", MONDAY.toString()))
                .andExpect(status().isNotFound());
    }

    @Test
    void getAvailability_withInactiveService_shouldReturnNotFound() throws Exception {
        haircut.setActive(false);

        mockMvc.perform(availability(haircut.getId(), MONDAY)).andExpect(status().isNotFound());
    }

    @Test
    void getAvailability_withServiceOfOtherProvider_shouldReturnNotFound() throws Exception {
        User otherOwner = users.save(new User("dan@barber.example", "hash", "Dan", "D"));
        Provider barber = providers.save(new Provider(otherOwner, "Barber Dan"));
        ServiceOffering shave = services.save(new ServiceOffering(barber, "Shave", 30, new BigDecimal("30.00"), "RON"));

        mockMvc.perform(availability(shave.getId(), MONDAY)).andExpect(status().isNotFound());
    }

    @Test
    void getAvailability_withUnknownStaff_shouldReturnNotFound() throws Exception {
        mockMvc.perform(availability(haircut.getId(), MONDAY).param("staffId", "999999"))
                .andExpect(status().isNotFound());
    }

    @Test
    void getAvailability_withMissingParams_shouldReturnBadRequest() throws Exception {
        mockMvc.perform(get("/api/providers/{providerId}/availability", salon.getId()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getAvailability_withInvalidDate_shouldReturnBadRequest() throws Exception {
        mockMvc.perform(get("/api/providers/{providerId}/availability", salon.getId())
                        .param("serviceId", haircut.getId().toString())
                        .param("date", "next-monday"))
                .andExpect(status().isBadRequest());
    }

    private MockHttpServletRequestBuilder availability(Long serviceId, LocalDate date) {
        return get("/api/providers/{providerId}/availability", salon.getId())
                .param("serviceId", serviceId.toString())
                .param("date", date.toString());
    }

    private static Instant local(int hour, int minute) {
        return MONDAY.atTime(hour, minute).atZone(BUCHAREST).toInstant();
    }
}
