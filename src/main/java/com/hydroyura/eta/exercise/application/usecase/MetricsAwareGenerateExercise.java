package com.hydroyura.eta.exercise.application.usecase;

import com.hydroyura.eta.exercise.api.exercise.ExerciseDto;
import com.hydroyura.eta.exercise.api.exercise.GenerateExercise;
import com.hydroyura.eta.exercise.api.exercise.GenerateExerciseCommand;
import com.hydroyura.eta.exercise.api.exercise.TopicAccessDeniedException;
import com.hydroyura.eta.exercise.api.exercise.TopicUnavailableException;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.Locale;
import java.util.Objects;

/**
 * Декоратор порта {@link GenerateExercise}, экспортирующий бизнес-счётчик
 * {@code eta.exercise.generation} (теги {@code type} и {@code outcome}).
 *
 * <p>Оборачивает use case, поэтому одна попытка генерации (включая внутренние retry
 * персистенции) инкрементирует счётчик ровно один раз; исход {@code error} покрывает и
 * LLM-сбои, и сбои персистенции. Отказ из-за недоступной (скрытой) темы — бизнес-отказ, а не
 * сбой генерации: он считается отдельным исходом {@code topic_unavailable} и не искажает долю
 * {@code error}. Отказ по тарифному плану ({@link TopicAccessDeniedException}) — тоже бизнес-отказ: он
 * не считается ни успехом, ни сбоем генерации и учитывается отдельным счётчиком
 * {@code eta.exercise.access.denied} (тег {@code tier} — требуемый уровень темы). Исключение
 * пробрасывается без изменения контракта.</p>
 */
public class MetricsAwareGenerateExercise implements GenerateExercise {

    private static final String METRIC_NAME = "eta.exercise.generation";

    private static final String TYPE_TAG = "type";

    private static final String OUTCOME_TAG = "outcome";

    private static final String OUTCOME_SUCCESS = "success";

    private static final String OUTCOME_ERROR = "error";

    private static final String OUTCOME_TOPIC_UNAVAILABLE = "topic_unavailable";

    private static final String ACCESS_DENIED_METRIC_NAME = "eta.exercise.access.denied";

    private static final String TIER_TAG = "tier";

    private final GenerateExercise delegate;

    private final MeterRegistry meterRegistry;

    public MetricsAwareGenerateExercise(GenerateExercise delegate, MeterRegistry meterRegistry) {
        this.delegate = Objects.requireNonNull(delegate, "delegate must not be null");
        this.meterRegistry = Objects.requireNonNull(meterRegistry, "meterRegistry must not be null");
    }

    @Override
    public ExerciseDto execute(GenerateExerciseCommand command) {
        Objects.requireNonNull(command, "command must not be null");

        var type = command.type().name().toLowerCase(Locale.ROOT);
        try {
            var result = delegate.execute(command);
            counter(type, OUTCOME_SUCCESS).increment();
            return result;
        } catch (TopicUnavailableException e) {
            counter(type, OUTCOME_TOPIC_UNAVAILABLE).increment();
            throw e;
        } catch (TopicAccessDeniedException e) {
            Counter.builder(ACCESS_DENIED_METRIC_NAME)
                    .tag(TIER_TAG, e.requiredTier().name().toLowerCase(Locale.ROOT))
                    .register(meterRegistry)
                    .increment();
            throw e;
        } catch (RuntimeException e) {
            counter(type, OUTCOME_ERROR).increment();
            throw e;
        }
    }

    private Counter counter(String type, String outcome) {
        return Counter.builder(METRIC_NAME)
                .tag(TYPE_TAG, type)
                .tag(OUTCOME_TAG, outcome)
                .register(meterRegistry);
    }
}
