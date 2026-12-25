package com.hydroyura.eta.dictionary.domain.word;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Objects;

/**
 * Доменное правило расписания повторений слова (issue #102, design D1/D2):
 * лестница интервалов по числу верных повторений и UTC-дата «сегодня» из инъектируемого
 * {@link Clock}.
 */
public final class ReviewSchedule {

    private ReviewSchedule() {
    }

    /**
     * «Сегодня» — текущая UTC-дата из {@link Clock}; часовой пояс самого {@code Clock} не влияет
     * на результат.
     */
    public static LocalDate today(Clock clock) {
        Objects.requireNonNull(clock, "clock must not be null");
        return LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC);
    }

    /**
     * Дата следующего повторения после {@code repetitions} верных ответов:
     * 0 → сегодня, 1 → +1 день, 2 → +3 дня, 3 → +7 дней, 4 → +14 дней, ≥ 5 → +30 дней.
     */
    public static LocalDate nextDate(LocalDate today, int repetitions) {
        Objects.requireNonNull(today, "today must not be null");
        return today.plusDays(intervalDays(repetitions));
    }

    /** Интервал в днях для числа верных повторений по лестнице. */
    static int intervalDays(int repetitions) {
        if (repetitions <= 0) {
            return 0;
        }
        return switch (repetitions) {
            case 1 -> 1;
            case 2 -> 3;
            case 3 -> 7;
            case 4 -> 14;
            default -> 30;
        };
    }
}
