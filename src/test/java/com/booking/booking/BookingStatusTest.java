package com.booking.booking;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class BookingStatusTest {

    @ParameterizedTest
    @EnumSource(value = BookingStatus.class, names = {"PENDING", "CONFIRMED"})
    void blocksSlot_withActiveStatus_shouldReturnTrue(BookingStatus status) {
        assertThat(status.blocksSlot()).isTrue();
    }

    @ParameterizedTest
    @EnumSource(value = BookingStatus.class, names = {"PENDING", "CONFIRMED"}, mode = EnumSource.Mode.EXCLUDE)
    void blocksSlot_withInactiveStatus_shouldReturnFalse(BookingStatus status) {
        assertThat(status.blocksSlot()).isFalse();
    }
}
