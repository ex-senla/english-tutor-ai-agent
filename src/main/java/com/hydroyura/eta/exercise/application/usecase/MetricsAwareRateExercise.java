package com.hydroyura.eta.exercise.application.usecase;

import com.hydroyura.eta.exercise.api.exercise.RateExercise;
import com.hydroyura.eta.exercise.api.exercise.RateExerciseCommand;
import com.hydroyura.eta.exercise.api.exercise.RateExerciseResult;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.Locale;
import java.util.Objects;

/**
 * Декоратор порта {@link RateExercise}, экспортирующий бизнес-счётчик {@code eta.exercise.feedback}
 * (теги {@code rating} = {@code good}|{@code bad} и {@code type} — lowercase-имя {@code ExerciseType}
 * в конвенции {@code eta.exercise.generation}). Инкремент — только при реальном изменении оценки
 * ({@code changed=true}); повтор той же оценки счётчик не меняет. Исключение делегата
 * пробрасывается без инкремента.
 */
public class MetricsAwareRateExercise implements RateExercise {

    private static final String METRIC_NAME = "eta.exercise.feedback";

    private static final String RATING_TAG = "rating";

    private static final String TYPE_TAG = "type";

    private final RateExercise delegate;

    private final MeterRegistry meterRegistry;

    public MetricsAwareRateExercise(RateExercise delegate, MeterRegistry meterRegistry) {
        this.delegate = Objects.requireNonNull(delegate, "delegate must not be null");
        this.meterRegistry = Objects.requireNonNull(meterRegistry, "meterRegistry must not be null");
    }

    @Override
    public RateExerciseResult execute(RateExerciseCommand command) {
        Objects.requireNonNull(command, "command must not be null");
        var result = delegate.execute(command);
        if (result.changed()) {
            Counter.builder(METRIC_NAME)
                    .tag(RATING_TAG, result.rating().name().toLowerCase(Locale.ROOT))
                    .tag(TYPE_TAG, result.type().name().toLowerCase(Locale.ROOT))
                    .register(meterRegistry)
                    .increment();
        }
        return result;
    }
}
