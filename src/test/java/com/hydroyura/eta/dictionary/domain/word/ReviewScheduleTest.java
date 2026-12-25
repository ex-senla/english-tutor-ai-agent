package com.hydroyura.eta.dictionary.domain.word;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class ReviewScheduleTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 3, 10);

    @ParameterizedTest
    @CsvSource({
            "0, 0",
            "1, 1",
            "2, 3",
            "3, 7",
            "4, 14",
            "5, 30",
            "6, 30",
            "10, 30"
    })
    void shouldFollowIntervalLadder(int repetitions, int expectedDays) {
        assertThat(ReviewSchedule.nextDate(TODAY, repetitions)).isEqualTo(TODAY.plusDays(expectedDays));
    }

    @Test
    void shouldUseUtcDateFromFixedClock() {
        var clock = Clock.fixed(Instant.parse("2026-03-10T23:30:00Z"), ZoneOffset.UTC);
        assertThat(ReviewSchedule.today(clock)).isEqualTo(LocalDate.of(2026, 3, 10));
    }

    @Test
    void shouldUseUtcDateRegardlessOfClockZone() {
        var clock = Clock.fixed(Instant.parse("2026-03-10T23:30:00Z"), ZoneOffset.ofHours(3));
        assertThat(ReviewSchedule.today(clock)).isEqualTo(LocalDate.of(2026, 3, 10));
    }

    @Test
    void shouldRejectNullArguments() {
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> ReviewSchedule.today(null))
                .isInstanceOf(NullPointerException.class);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> ReviewSchedule.nextDate(null, 1))
                .isInstanceOf(NullPointerException.class);
    }
}
