package com.hydroyura.eta.chatbot.application.ratelimit;

import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import java.util.ArrayDeque;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory скользящее окно лимита LLM-вызовов на учителя.
 *
 * <p>На каждого учителя — три deque групп ({@code generate}/{@code translate}/{@code validate}) и
 * глобальная deque. Проверка и потребление — одна атомарная операция (check-and-consume) под
 * per-teacher lock: вытесняются метки старше {@code window}, затем при достижении лимита группы
 * или глобального потолка — отказ без потребления, иначе — добавление метки и разрешение.</p>
 *
 * <p>Хранение только в памяти процесса: после рестарта лимиты начинаются с нуля. {@link Clock}
 * инъектируется для тестируемости (подвижное время в unit-тестах).</p>
 */
public class LlmRateLimiter {

    private static final String REJECTED_COUNTER = "eta.llm.rate_limit.rejected";

    private static final String GROUP_TAG = "group";

    private final LlmRateLimitProperties properties;

    private final Clock clock;

    private final MeterRegistry meterRegistry;

    private final ConcurrentHashMap<TeacherId, TeacherBuckets> buckets = new ConcurrentHashMap<>();

    public LlmRateLimiter(LlmRateLimitProperties properties, Clock clock, MeterRegistry meterRegistry) {
        this.properties = Objects.requireNonNull(properties, "properties must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
        this.meterRegistry = Objects.requireNonNull(meterRegistry, "meterRegistry must not be null");
    }

    /**
     * Пытается зарезервировать один вызов группы {@code group} для учителя {@code teacherId}.
     *
     * @return {@code true}, если вызов разрешён (и расход зарезервирован), иначе {@code false}
     */
    public boolean tryAcquire(LlmRateGroup group, TeacherId teacherId) {
        Objects.requireNonNull(group, "group must not be null");
        Objects.requireNonNull(teacherId, "teacherId must not be null");

        var teacher = buckets.computeIfAbsent(teacherId, ignored -> new TeacherBuckets());
        synchronized (teacher) {
            var now = clock.millis();
            var windowMillis = properties.getWindow().toMillis();

            prune(teacher.generate, now, windowMillis);
            prune(teacher.translate, now, windowMillis);
            prune(teacher.validate, now, windowMillis);
            prune(teacher.global, now, windowMillis);

            var groupBucket = groupBucket(teacher, group);
            if (groupBucket.size() >= groupLimit(group) || teacher.global.size() >= properties.getGlobal()) {
                recordRejection(group);
                return false;
            }

            groupBucket.addLast(now);
            teacher.global.addLast(now);
            return true;
        }
    }

    private static ArrayDeque<Long> groupBucket(TeacherBuckets teacher, LlmRateGroup group) {
        return switch (group) {
            case GENERATE -> teacher.generate;
            case TRANSLATE -> teacher.translate;
            case VALIDATE -> teacher.validate;
        };
    }

    private int groupLimit(LlmRateGroup group) {
        return switch (group) {
            case GENERATE -> properties.getGenerate();
            case TRANSLATE -> properties.getTranslate();
            case VALIDATE -> properties.getValidate();
        };
    }

    private void recordRejection(LlmRateGroup group) {
        Counter.builder(REJECTED_COUNTER)
                .tag(GROUP_TAG, group.name().toLowerCase(Locale.ROOT))
                .register(meterRegistry)
                .increment();
    }

    private static void prune(ArrayDeque<Long> timestamps, long now, long windowMillis) {
        timestamps.removeIf(timestamp -> now - timestamp >= windowMillis);
    }

    private static final class TeacherBuckets {

        private final ArrayDeque<Long> generate = new ArrayDeque<>();

        private final ArrayDeque<Long> translate = new ArrayDeque<>();

        private final ArrayDeque<Long> validate = new ArrayDeque<>();

        private final ArrayDeque<Long> global = new ArrayDeque<>();
    }
}
