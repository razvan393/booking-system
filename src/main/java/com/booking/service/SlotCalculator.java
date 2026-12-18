package com.booking.service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Pure availability math, no Spring or database: easy to unit test.
 * All intervals are half-open [start, end), so back-to-back bookings don't overlap.
 */
public final class SlotCalculator {

    public record Interval(Instant start, Instant end) {
        boolean overlaps(Interval other) {
            return start.isBefore(other.end) && other.start.isBefore(end);
        }
    }

    public record Slot(Instant startsAt, Instant endsAt, List<Long> staffIds) {
    }

    private SlotCalculator() {
    }

    /**
     * @param workingWindows opening hours for the day
     * @param blocked        provider-wide closures (time off)
     * @param busyByStaff    every staff member to consider, with their existing bookings
     * @param duration       service length
     * @param step           distance between candidate start times inside a window
     * @param notBefore      slots must start after this instant (usually "now")
     * @return slots sorted by start, each with at least one free staff member (ids ascending)
     */
    public static List<Slot> calculate(Collection<Interval> workingWindows,
                                       Collection<Interval> blocked,
                                       Map<Long, ? extends Collection<Interval>> busyByStaff,
                                       Duration duration,
                                       Duration step,
                                       Instant notBefore) {
        if (duration.isNegative() || duration.isZero() || step.isNegative() || step.isZero()) {
            throw new IllegalArgumentException("duration and step must be positive");
        }
        // Keyed by start time: overlapping windows would otherwise produce duplicate slots.
        SortedMap<Instant, SortedSet<Long>> freeStaffByStart = new TreeMap<>();

        for (Interval window : workingWindows) {
            for (Instant start = window.start();
                 !start.plus(duration).isAfter(window.end());
                 start = start.plus(step)) {
                if (!start.isAfter(notBefore)) {
                    continue;
                }
                Interval candidate = new Interval(start, start.plus(duration));
                if (overlapsAny(candidate, blocked)) {
                    continue;
                }
                for (var entry : busyByStaff.entrySet()) {
                    if (!overlapsAny(candidate, entry.getValue())) {
                        freeStaffByStart.computeIfAbsent(start, k -> new TreeSet<>()).add(entry.getKey());
                    }
                }
            }
        }

        List<Slot> slots = new ArrayList<>(freeStaffByStart.size());
        freeStaffByStart.forEach((start, staff) ->
                slots.add(new Slot(start, start.plus(duration), List.copyOf(staff))));
        return slots;
    }

    private static boolean overlapsAny(Interval candidate, Collection<Interval> intervals) {
        return intervals.stream().anyMatch(candidate::overlaps);
    }
}
