package com.hydroyura.eta.chatbot.application.progress;

import com.hydroyura.eta.chatbot.domain.chat.ProgressPeriod;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Objects;
import java.util.Optional;

/**
 * Преобразование пресета периода в границы отчёта: «7 дней» — с 00:00 дня (сегодня−6),
 * «30 дней» — с 00:00 дня (сегодня−29), «Всё время» — без нижней границы; верхняя граница —
 * момент формирования ({@code clock.instant()}). Зона по умолчанию — {@code ZoneId.systemDefault()},
 * в тестах передаётся явно.
 */
public class ProgressPeriods {

    private final Clock clock;

    private final ZoneId zone;

    public ProgressPeriods(Clock clock) {
        this(clock, ZoneId.systemDefault());
    }

    public ProgressPeriods(Clock clock, ZoneId zone) {
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
        this.zone = Objects.requireNonNull(zone, "zone must not be null");
    }

    public ProgressRange range(ProgressPeriod period) {
        return range(period, clock);
    }

    public ProgressRange range(ProgressPeriod period, Clock moment) {
        Objects.requireNonNull(period, "period must not be null");
        Objects.requireNonNull(moment, "moment must not be null");
        var instant = moment.instant();
        var today = LocalDate.ofInstant(instant, zone);
        var from = switch (period) {
            case SEVEN_DAYS -> Optional.of(today.minusDays(6).atStartOfDay(zone).toInstant());
            case THIRTY_DAYS -> Optional.of(today.minusDays(29).atStartOfDay(zone).toInstant());
            case ALL_TIME -> Optional.<Instant>empty();
        };
        return new ProgressRange(from, instant);
    }

    public ZoneId zone() {
        return zone;
    }
}
