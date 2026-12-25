package com.hydroyura.eta.chatbot.application.progress;

import com.hydroyura.eta.chatbot.domain.chat.ProgressPeriod;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ProgressPeriodsTest {

    private static final ZoneId UTC = ZoneOffset.UTC;

    private static final Instant NOW = Instant.parse("2026-12-21T15:00:00Z");

    @Test
    void sevenDaysShouldStartAtMidnightSixDaysAgo() {
        var periods = new ProgressPeriods(Clock.fixed(NOW, UTC), UTC);

        var range = periods.range(ProgressPeriod.SEVEN_DAYS);

        assertThat(range.from()).contains(Instant.parse("2026-12-15T00:00:00Z"));
        assertThat(range.to()).isEqualTo(NOW);
        assertThat(range.from().orElseThrow()).isBefore(range.to());
    }

    @Test
    void thirtyDaysShouldStartAtMidnightTwentyNineDaysAgo() {
        var periods = new ProgressPeriods(Clock.fixed(NOW, UTC), UTC);

        var range = periods.range(ProgressPeriod.THIRTY_DAYS);

        assertThat(range.from()).contains(Instant.parse("2026-11-22T00:00:00Z"));
        assertThat(range.to()).isEqualTo(NOW);
    }

    @Test
    void allTimeShouldHaveNoLowerBound() {
        var periods = new ProgressPeriods(Clock.fixed(NOW, UTC), UTC);

        var range = periods.range(ProgressPeriod.ALL_TIME);

        assertThat(range.from()).isEmpty();
        assertThat(range.to()).isEqualTo(NOW);
    }

    @Test
    void boundariesShouldBeCalendarDayBasedNotRollingHours() {
        var midnight = Instant.parse("2026-12-21T00:00:00Z");
        var endOfDay = Instant.parse("2026-12-21T23:59:59.999Z");

        var atMidnight = new ProgressPeriods(Clock.fixed(midnight, UTC), UTC)
                .range(ProgressPeriod.SEVEN_DAYS);
        var atEndOfDay = new ProgressPeriods(Clock.fixed(endOfDay, UTC), UTC)
                .range(ProgressPeriod.SEVEN_DAYS);

        assertThat(atMidnight.from()).contains(Instant.parse("2026-12-15T00:00:00Z"));
        assertThat(atEndOfDay.from()).contains(Instant.parse("2026-12-15T00:00:00Z"));
        assertThat(atMidnight.to()).isEqualTo(midnight);
        assertThat(atMidnight.from().orElseThrow()).isBefore(atMidnight.to());
    }

    @Test
    void shouldRespectExplicitZoneWithDaylightSavingTransition() {
        var berlin = ZoneId.of("Europe/Berlin");
        var instant = Instant.parse("2026-03-29T10:00:00Z");
        var periods = new ProgressPeriods(Clock.fixed(instant, UTC), berlin);

        var range = periods.range(ProgressPeriod.SEVEN_DAYS);

        var expected = LocalDate.of(2026, 3, 23).atStartOfDay(berlin).toInstant();
        assertThat(range.from()).contains(expected);
        assertThat(range.to()).isEqualTo(instant);
    }

    @Test
    void periodCodeShouldRoundTripAndRejectUnknown() {
        for (var period : ProgressPeriod.values()) {
            assertThat(ProgressPeriod.fromCode(period.code())).contains(period);
        }
        assertThat(ProgressPeriod.fromCode("bogus")).isEmpty();
        assertThat(ProgressPeriod.fromCode("")).isEmpty();
        assertThat(ProgressPeriod.fromCode(null)).isEmpty();
        assertThat(ProgressPeriod.SEVEN_DAYS.code()).isEqualTo("7d");
        assertThat(ProgressPeriod.THIRTY_DAYS.code()).isEqualTo("30d");
        assertThat(ProgressPeriod.ALL_TIME.code()).isEqualTo("all");
    }

    @Test
    void rangeWithExplicitClockShouldUseThatMoment() {
        var periods = new ProgressPeriods(Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), UTC), UTC);
        var moment = Clock.fixed(Instant.parse("2026-12-21T15:00:00Z"), UTC);

        var range = periods.range(ProgressPeriod.THIRTY_DAYS, moment);

        assertThat(range.from()).isEqualTo(Optional.of(Instant.parse("2026-11-22T00:00:00Z")));
        assertThat(range.to()).isEqualTo(moment.instant());
    }
}
