package com.booking.web.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.endsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.booking.domain.Booking;
import com.booking.domain.BookingStatus;
import com.booking.domain.BookingStatusHistory;
import com.booking.domain.Provider;
import com.booking.domain.ProviderStaff;
import com.booking.domain.ServiceOffering;
import com.booking.domain.StaffRole;
import com.booking.domain.User;
import com.booking.domain.UserRole;
import com.booking.domain.WorkingHours;
import com.booking.repository.BookingRepository;
import com.booking.repository.BookingStatusHistoryRepository;
import com.booking.repository.ProviderRepository;
import com.booking.repository.ProviderStaffRepository;
import com.booking.repository.ServiceOfferingRepository;
import com.booking.repository.UserRepository;
import com.booking.repository.WorkingHoursRepository;
import com.booking.service.TokenService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/**
 * Booking endpoints end to end, with real JWTs from TokenService.
 * Salon has one staff member (the owner, Ana), opens Mondays 09:00–12:00 Bucharest time,
 * and offers a 60 minute haircut.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("its")
@Transactional
class BookingControllerIT {

    private static final ZoneId BUCHAREST = ZoneId.of("Europe/Bucharest");
    private static final LocalDate MONDAY = LocalDate.now(BUCHAREST)
            .with(TemporalAdjusters.next(DayOfWeek.MONDAY)).plusWeeks(1);
    private static final Instant TEN_AM = MONDAY.atTime(10, 0).atZone(BUCHAREST).toInstant();

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired TokenService tokenService;
    @Autowired UserRepository users;
    @Autowired ProviderRepository providers;
    @Autowired ProviderStaffRepository staffMembers;
    @Autowired ServiceOfferingRepository services;
    @Autowired WorkingHoursRepository workingHours;
    @Autowired BookingRepository bookings;
    @Autowired BookingStatusHistoryRepository history;

    private User owner;
    private User customer;
    private User stranger;
    private Provider salon;
    private ProviderStaff ana;
    private ServiceOffering haircut;

    @BeforeEach
    void setUp() {
        owner = users.save(new User("ana@salon.example", "hash", "Ana", "Pop"));
        owner.setRole(UserRole.PROVIDER);
        customer = users.save(new User("ion@example.com", "hash", "Ion", "Ionescu"));
        stranger = users.save(new User("maria@example.com", "hash", "Maria", "M"));
        salon = providers.save(new Provider(owner, "Salon Ana"));
        ana = staffMembers.save(new ProviderStaff(salon, owner, StaffRole.OWNER));
        haircut = services.save(new ServiceOffering(salon, "Haircut", 60, new BigDecimal("80.00"), "RON"));
        workingHours.save(new WorkingHours(salon, DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(12, 0)));
    }

    // ---------- POST /api/bookings ----------

    @Test
    void create_withFreeSlot_shouldReturnCreatedPendingBooking() throws Exception {
        createBooking(customer, TEN_AM, "First visit")
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/bookings/" + lastBookingId())))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.customerId").value(customer.getId()))
                .andExpect(jsonPath("$.providerId").value(salon.getId()))
                .andExpect(jsonPath("$.serviceId").value(haircut.getId()))
                .andExpect(jsonPath("$.staffId").value(ana.getId()))
                .andExpect(jsonPath("$.serviceName").value("Haircut"))
                .andExpect(jsonPath("$.durationMinutes").value(60))
                .andExpect(jsonPath("$.totalPrice").value(80.00))
                .andExpect(jsonPath("$.currency").value("RON"))
                .andExpect(jsonPath("$.startsAt").value(TEN_AM.toString()))
                .andExpect(jsonPath("$.endsAt").value(TEN_AM.plusSeconds(3600).toString()))
                .andExpect(jsonPath("$.notes").value("First visit"));

        List<BookingStatusHistory> entries = history.findByBookingIdOrderByCreatedAtAsc(lastBookingId());
        assertThat(entries).singleElement().satisfies(h -> {
            assertThat(h.getOldStatus()).isNull();
            assertThat(h.getNewStatus()).isEqualTo(BookingStatus.PENDING);
        });
    }

    @Test
    void create_whenSlotAlreadyBooked_shouldReturnConflict() throws Exception {
        createBooking(customer, TEN_AM, null).andExpect(status().isCreated());

        createBooking(stranger, TEN_AM, null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Requested time slot is not available."));
    }

    @Test
    void create_whenOverlappingExistingBooking_shouldReturnConflict() throws Exception {
        createBooking(customer, TEN_AM, null).andExpect(status().isCreated());

        createBooking(stranger, TEN_AM.plusSeconds(30 * 60), null).andExpect(status().isConflict());
    }

    @Test
    void create_outsideWorkingHours_shouldReturnConflict() throws Exception {
        Instant sevenPm = MONDAY.atTime(19, 0).atZone(BUCHAREST).toInstant();

        createBooking(customer, sevenPm, null).andExpect(status().isConflict());
    }

    @Test
    void create_offTheSlotGrid_shouldReturnConflict() throws Exception {
        createBooking(customer, TEN_AM.plusSeconds(7 * 60), null).andExpect(status().isConflict());
    }

    @Test
    void create_withUnknownService_shouldReturnNotFound() throws Exception {
        mockMvc.perform(post("/api/bookings").header("Authorization", bearer(customer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"serviceId": 999999, "startsAt": "%s"}
                                """.formatted(TEN_AM)))
                .andExpect(status().isNotFound());
    }

    @Test
    void create_withStartInPast_shouldReturnBadRequest() throws Exception {
        createBooking(customer, Instant.parse("2020-01-06T08:00:00Z"), null)
                .andExpect(status().isBadRequest());
    }

    @Test
    void create_withoutServiceId_shouldReturnBadRequest() throws Exception {
        mockMvc.perform(post("/api/bookings").header("Authorization", bearer(customer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"startsAt": "%s"}
                                """.formatted(TEN_AM)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void create_withoutToken_shouldReturnUnauthorized() throws Exception {
        mockMvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"serviceId": %d, "startsAt": "%s"}
                                """.formatted(haircut.getId(), TEN_AM)))
                .andExpect(status().isUnauthorized());
        assertThat(bookings.count()).isZero();
    }

    // ---------- GET /api/bookings/{id} ----------

    @Test
    void get_byCustomer_shouldReturnBooking() throws Exception {
        Booking booking = existingBooking();

        mockMvc.perform(get("/api/bookings/{id}", booking.getId()).header("Authorization", bearer(customer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(booking.getId()));
    }

    @Test
    void get_byProviderOwner_shouldReturnBooking() throws Exception {
        Booking booking = existingBooking();

        mockMvc.perform(get("/api/bookings/{id}", booking.getId()).header("Authorization", bearer(owner)))
                .andExpect(status().isOk());
    }

    @Test
    void get_byUnrelatedUser_shouldReturnForbidden() throws Exception {
        Booking booking = existingBooking();

        mockMvc.perform(get("/api/bookings/{id}", booking.getId()).header("Authorization", bearer(stranger)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void get_withUnknownId_shouldReturnNotFound() throws Exception {
        mockMvc.perform(get("/api/bookings/{id}", 999_999L).header("Authorization", bearer(customer)))
                .andExpect(status().isNotFound());
    }

    // ---------- GET /api/bookings/my ----------

    @Test
    void getMyBookings_shouldReturnOnlyCallersBookingsNewestFirst() throws Exception {
        Booking early = bookings.save(new Booking(customer, haircut, ana, TEN_AM.minusSeconds(3600)));
        Booking late = bookings.save(new Booking(customer, haircut, ana, TEN_AM.plusSeconds(3600)));
        bookings.save(new Booking(stranger, haircut, ana, TEN_AM));

        mockMvc.perform(get("/api/bookings/my").header("Authorization", bearer(customer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(late.getId()))
                .andExpect(jsonPath("$[1].id").value(early.getId()));
    }

    // ---------- PATCH /api/bookings/{id}/cancel ----------

    @Test
    void cancel_byCustomer_shouldCancelRecordReasonAndFreeSlot() throws Exception {
        Booking booking = existingBooking();

        mockMvc.perform(patch("/api/bookings/{id}/cancel", booking.getId())
                        .header("Authorization", bearer(customer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reason": "Can't make it"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        assertThat(history.findByBookingIdOrderByCreatedAtAsc(booking.getId()))
                .singleElement()
                .satisfies(h -> {
                    assertThat(h.getOldStatus()).isEqualTo(BookingStatus.PENDING);
                    assertThat(h.getNewStatus()).isEqualTo(BookingStatus.CANCELLED);
                    assertThat(h.getReason()).isEqualTo("Can't make it");
                    assertThat(h.getChangedBy().getId()).isEqualTo(customer.getId());
                });
        // The slot can be booked again.
        createBooking(stranger, TEN_AM, null).andExpect(status().isCreated());
    }

    @Test
    void cancel_withoutBody_shouldCancel() throws Exception {
        Booking booking = existingBooking();

        mockMvc.perform(patch("/api/bookings/{id}/cancel", booking.getId()).header("Authorization", bearer(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
    }

    @Test
    void cancel_twice_shouldReturnConflict() throws Exception {
        Booking booking = existingBooking();
        booking.cancel();

        mockMvc.perform(patch("/api/bookings/{id}/cancel", booking.getId()).header("Authorization", bearer(customer)))
                .andExpect(status().isConflict());
    }

    @Test
    void cancel_byUnrelatedUser_shouldReturnForbidden() throws Exception {
        Booking booking = existingBooking();

        mockMvc.perform(patch("/api/bookings/{id}/cancel", booking.getId()).header("Authorization", bearer(stranger)))
                .andExpect(status().isForbidden());
        assertThat(bookings.findById(booking.getId()).orElseThrow().getStatus()).isEqualTo(BookingStatus.PENDING);
    }

    // ---------- PATCH /api/bookings/{id}/confirm ----------

    @Test
    void confirm_byProviderOwner_shouldConfirm() throws Exception {
        Booking booking = existingBooking();

        mockMvc.perform(patch("/api/bookings/{id}/confirm", booking.getId()).header("Authorization", bearer(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));

        assertThat(history.findByBookingIdOrderByCreatedAtAsc(booking.getId()))
                .singleElement()
                .satisfies(h -> assertThat(h.getNewStatus()).isEqualTo(BookingStatus.CONFIRMED));
    }

    @Test
    void confirm_byStaffMember_shouldConfirm() throws Exception {
        User employee = users.save(new User("mihai@salon.example", "hash", "Mihai", "Popa"));
        staffMembers.save(new ProviderStaff(salon, employee, StaffRole.STAFF));
        Booking booking = existingBooking();

        mockMvc.perform(patch("/api/bookings/{id}/confirm", booking.getId()).header("Authorization", bearer(employee)))
                .andExpect(status().isOk());
    }

    @Test
    void confirm_byCustomer_shouldReturnForbidden() throws Exception {
        Booking booking = existingBooking();

        mockMvc.perform(patch("/api/bookings/{id}/confirm", booking.getId()).header("Authorization", bearer(customer)))
                .andExpect(status().isForbidden());
    }

    @Test
    void confirm_cancelledBooking_shouldReturnConflict() throws Exception {
        Booking booking = existingBooking();
        booking.cancel();

        mockMvc.perform(patch("/api/bookings/{id}/confirm", booking.getId()).header("Authorization", bearer(owner)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Booking cannot change from CANCELLED to CONFIRMED."));
    }

    // ---------- GET /api/providers/{id}/bookings ----------

    @Test
    void getProviderBookings_byOwner_shouldReturnAllSortedByStart() throws Exception {
        Booking late = bookings.save(new Booking(customer, haircut, ana, TEN_AM.plusSeconds(3600)));
        Booking early = bookings.save(new Booking(stranger, haircut, ana, TEN_AM.minusSeconds(3600)));

        mockMvc.perform(get("/api/providers/{id}/bookings", salon.getId()).header("Authorization", bearer(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(early.getId()))
                .andExpect(jsonPath("$[1].id").value(late.getId()));
    }

    @Test
    void getProviderBookings_withStatusFilter_shouldReturnMatchingOnly() throws Exception {
        Booking confirmed = bookings.save(new Booking(customer, haircut, ana, TEN_AM));
        confirmed.confirm();
        bookings.save(new Booking(stranger, haircut, ana, TEN_AM.plusSeconds(3600)));

        mockMvc.perform(get("/api/providers/{id}/bookings", salon.getId())
                        .param("status", "CONFIRMED")
                        .header("Authorization", bearer(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(confirmed.getId()));
    }

    @Test
    void getProviderBookings_byCustomer_shouldReturnForbidden() throws Exception {
        mockMvc.perform(get("/api/providers/{id}/bookings", salon.getId()).header("Authorization", bearer(customer)))
                .andExpect(status().isForbidden());
    }

    @Test
    void getProviderBookings_withoutToken_shouldReturnUnauthorized() throws Exception {
        mockMvc.perform(get("/api/providers/{id}/bookings", salon.getId()))
                .andExpect(status().isUnauthorized());
    }

    // ---------- helpers ----------

    private ResultActions createBooking(User as, Instant startsAt, String notes) throws Exception {
        ObjectNode body = objectMapper.createObjectNode()
                .put("serviceId", haircut.getId())
                .put("startsAt", startsAt.toString())
                .put("notes", notes);
        return mockMvc.perform(post("/api/bookings")
                .header("Authorization", bearer(as))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body.toString()));
    }

    private Booking existingBooking() {
        return bookings.save(new Booking(customer, haircut, ana, TEN_AM));
    }

    private Long lastBookingId() {
        return bookings.findAll().stream().map(Booking::getId).max(Long::compare).orElseThrow();
    }

    private String bearer(User user) {
        return "Bearer " + tokenService.issue(user).accessToken();
    }
}
