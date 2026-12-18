package com.booking.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.booking.service.SlotCalculator.Interval;
import com.booking.service.SlotCalculator.Slot;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SlotCalculatorTest {

    private static final Duration HOUR = Duration.ofHours(1);
    private static final Duration STEP = Duration.ofMinutes(30);
    private static final Instant LONG_AGO = Instant.parse("2000-01-01T00:00:00Z");

    /** 09:00–12:00 UTC on a fixed day. */
    private static final Interval MORNING = interval("09:00", "12:00");

    @Test
    void calculate_withFreeDay_shouldReturnEveryStepThatFitsInWindow() {
        List<Slot> slots = SlotCalculator.calculate(List.of(MORNING), List.of(),
                Map.of(1L, List.of()), HOUR, STEP, LONG_AGO);

        assertThat(slots).extracting(Slot::startsAt)
                .containsExactly(at("09:00"), at("09:30"), at("10:00"), at("10:30"), at("11:00"));
        assertThat(slots.getFirst().endsAt()).isEqualTo(at("10:00"));
        assertThat(slots).allSatisfy(s -> assertThat(s.staffIds()).containsExactly(1L));
    }

    @Test
    void calculate_withBooking_shouldDropOverlappingSlotsButKeepAdjacentOnes() {
        Map<Long, List<Interval>> busy = Map.of(1L, List.of(interval("10:00", "11:00")));

        List<Slot> slots = SlotCalculator.calculate(List.of(MORNING), List.of(), busy, HOUR, STEP, LONG_AGO);

        // 09:00–10:00 ends exactly when the booking starts and 11:00–12:00 starts when it ends.
        assertThat(slots).extracting(Slot::startsAt).containsExactly(at("09:00"), at("11:00"));
    }

    @Test
    void calculate_withTwoStaff_shouldListOnlyFreeStaffPerSlot() {
        Map<Long, List<Interval>> busy = Map.of(
                1L, List.of(interval("09:00", "10:00")),
                2L, List.of());

        List<Slot> slots = SlotCalculator.calculate(List.of(interval("09:00", "10:00")), List.of(), busy,
                HOUR, STEP, LONG_AGO);

        assertThat(slots).singleElement().satisfies(s -> assertThat(s.staffIds()).containsExactly(2L));
    }

    @Test
    void calculate_withAllStaffBusy_shouldReturnNoSlot() {
        Map<Long, List<Interval>> busy = Map.of(
                1L, List.of(interval("09:00", "10:00")),
                2L, List.of(interval("09:30", "10:30")));

        List<Slot> slots = SlotCalculator.calculate(List.of(interval("09:00", "10:00")), List.of(), busy,
                HOUR, STEP, LONG_AGO);

        assertThat(slots).isEmpty();
    }

    @Test
    void calculate_withNoStaff_shouldReturnNoSlot() {
        assertThat(SlotCalculator.calculate(List.of(MORNING), List.of(), Map.of(), HOUR, STEP, LONG_AGO))
                .isEmpty();
    }

    @Test
    void calculate_withTimeOff_shouldDropOverlappingSlots() {
        List<Slot> slots = SlotCalculator.calculate(List.of(MORNING), List.of(interval("09:45", "11:00")),
                Map.of(1L, List.of()), HOUR, STEP, LONG_AGO);

        assertThat(slots).extracting(Slot::startsAt).containsExactly(at("11:00"));
    }

    @Test
    void calculate_shouldSkipSlotsStartingAtOrBeforeNow() {
        List<Slot> slots = SlotCalculator.calculate(List.of(MORNING), List.of(), Map.of(1L, List.of()),
                HOUR, STEP, at("10:00"));

        assertThat(slots).extracting(Slot::startsAt).containsExactly(at("10:30"), at("11:00"));
    }

    @Test
    void calculate_withSplitShift_shouldReturnSlotsFromBothWindowsSorted() {
        List<Slot> slots = SlotCalculator.calculate(
                List.of(interval("14:00", "15:00"), interval("09:00", "10:00")),
                List.of(), Map.of(1L, List.of()), HOUR, STEP, LONG_AGO);

        assertThat(slots).extracting(Slot::startsAt).containsExactly(at("09:00"), at("14:00"));
    }

    @Test
    void calculate_withOverlappingWindows_shouldNotDuplicateSlots() {
        List<Slot> slots = SlotCalculator.calculate(
                List.of(interval("09:00", "10:30"), interval("09:30", "10:30")),
                List.of(), Map.of(1L, List.of()), HOUR, STEP, LONG_AGO);

        assertThat(slots).extracting(Slot::startsAt).containsExactly(at("09:00"), at("09:30"));
    }

    @Test
    void calculate_withServiceLongerThanWindow_shouldReturnNoSlot() {
        assertThat(SlotCalculator.calculate(List.of(interval("09:00", "09:45")), List.of(),
                Map.of(1L, List.of()), HOUR, STEP, LONG_AGO)).isEmpty();
    }

    @Test
    void calculate_withZeroStep_shouldThrow() {
        assertThatThrownBy(() -> SlotCalculator.calculate(List.of(MORNING), List.of(), Map.of(),
                HOUR, Duration.ZERO, LONG_AGO))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static Interval interval(String from, String to) {
        return new Interval(at(from), at(to));
    }

    private static Instant at(String time) {
        return Instant.parse("2027-01-04T" + time + ":00Z");
    }
}
