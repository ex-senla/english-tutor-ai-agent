package com.hydroyura.eta.chatbot.application.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class LlmRateLimiterTest {

    @Test
    void shouldAcquireWithinGroupLimit() {
        var limiter = limiter(props(2, 10, 10, 1000, Duration.ofHours(24)), new MutableClock(Instant.EPOCH));
        var teacherId = TeacherId.generate();

        assertThat(limiter.tryAcquire(LlmRateGroup.GENERATE, teacherId)).isTrue();
        assertThat(limiter.tryAcquire(LlmRateGroup.GENERATE, teacherId)).isTrue();
        assertThat(limiter.tryAcquire(LlmRateGroup.GENERATE, teacherId)).isFalse();
    }

    @Test
    void shouldRejectOnGlobalCeilingBeforeGroupLimit() {
        var limiter = limiter(props(10, 10, 10, 2, Duration.ofHours(24)), new MutableClock(Instant.EPOCH));
        var teacherId = TeacherId.generate();

        assertThat(limiter.tryAcquire(LlmRateGroup.GENERATE, teacherId)).isTrue();
        assertThat(limiter.tryAcquire(LlmRateGroup.GENERATE, teacherId)).isTrue();
        assertThat(limiter.tryAcquire(LlmRateGroup.TRANSLATE, teacherId)).isFalse();
    }

    @Test
    void shouldFreeSlotWhenTimestampLeavesWindow() {
        var clock = new MutableClock(Instant.EPOCH);
        var limiter = limiter(props(1, 10, 10, 1000, Duration.ofSeconds(10)), clock);
        var teacherId = TeacherId.generate();

        assertThat(limiter.tryAcquire(LlmRateGroup.GENERATE, teacherId)).isTrue();
        assertThat(limiter.tryAcquire(LlmRateGroup.GENERATE, teacherId)).isFalse();

        clock.advance(Duration.ofSeconds(10));

        assertThat(limiter.tryAcquire(LlmRateGroup.GENERATE, teacherId)).isTrue();
    }

    @Test
    void shouldNotFreeSlotBeforeWindowElapses() {
        var clock = new MutableClock(Instant.EPOCH);
        var limiter = limiter(props(1, 10, 10, 1000, Duration.ofSeconds(10)), clock);
        var teacherId = TeacherId.generate();

        assertThat(limiter.tryAcquire(LlmRateGroup.GENERATE, teacherId)).isTrue();

        clock.advance(Duration.ofSeconds(9));

        assertThat(limiter.tryAcquire(LlmRateGroup.GENERATE, teacherId)).isFalse();
    }

    @Test
    void shouldNotConsumeLimitOnRejection() {
        var limiter = limiter(props(1, 10, 10, 1000, Duration.ofHours(24)), new MutableClock(Instant.EPOCH));
        var teacherId = TeacherId.generate();

        assertThat(limiter.tryAcquire(LlmRateGroup.GENERATE, teacherId)).isTrue();
        assertThat(limiter.tryAcquire(LlmRateGroup.GENERATE, teacherId)).isFalse();
        assertThat(limiter.tryAcquire(LlmRateGroup.GENERATE, teacherId)).isFalse();
    }

    @Test
    void shouldIsolateTeachers() {
        var limiter = limiter(props(1, 10, 10, 1000, Duration.ofHours(24)), new MutableClock(Instant.EPOCH));
        var firstTeacher = TeacherId.generate();
        var secondTeacher = TeacherId.generate();

        assertThat(limiter.tryAcquire(LlmRateGroup.GENERATE, firstTeacher)).isTrue();
        assertThat(limiter.tryAcquire(LlmRateGroup.GENERATE, firstTeacher)).isFalse();
        assertThat(limiter.tryAcquire(LlmRateGroup.GENERATE, secondTeacher)).isTrue();
    }

    @Test
    void shouldNotExceedLimitUnderConcurrentAcquisition() throws Exception {
        var limiter = limiter(props(5, 100, 100, 1000, Duration.ofHours(24)), new MutableClock(Instant.EPOCH));
        var teacherId = TeacherId.generate();
        var threadCount = 10;
        var executor = Executors.newFixedThreadPool(threadCount);
        var ready = new CountDownLatch(threadCount);
        var start = new CountDownLatch(1);
        var results = new ConcurrentLinkedQueue<Boolean>();

        try {
            for (var i = 0; i < threadCount; i++) {
                executor.submit(() -> {
                    ready.countDown();
                    try {
                        start.await();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                    results.add(limiter.tryAcquire(LlmRateGroup.GENERATE, teacherId));
                });
            }
            ready.await();
            start.countDown();
        } finally {
            executor.shutdown();
            executor.awaitTermination(10, TimeUnit.SECONDS);
        }

        assertThat(results.stream().filter(Boolean::booleanValue).count()).isEqualTo(5);
        assertThat(results.stream().filter(Boolean.FALSE::equals).count()).isEqualTo(5);
    }

    @Test
    void shouldRecordRejectionCounterTaggedWithGroup() {
        var meterRegistry = new SimpleMeterRegistry();
        var limiter = new LlmRateLimiter(props(1, 10, 10, 1000, Duration.ofHours(24)),
                new MutableClock(Instant.EPOCH), meterRegistry);
        var teacherId = TeacherId.generate();

        limiter.tryAcquire(LlmRateGroup.GENERATE, teacherId);
        limiter.tryAcquire(LlmRateGroup.GENERATE, teacherId);

        var counter = meterRegistry.find("eta.llm.rate_limit.rejected").tag("group", "generate").counter();
        assertThat(counter).isNotNull();
        assertThat(counter.count()).isEqualTo(1);
    }

    @Test
    void shouldResetConsumptionForNewLimiterInstance() {
        var first = limiter(props(1, 10, 10, 1000, Duration.ofHours(24)), new MutableClock(Instant.EPOCH));
        var teacherId = TeacherId.generate();
        assertThat(first.tryAcquire(LlmRateGroup.GENERATE, teacherId)).isTrue();
        assertThat(first.tryAcquire(LlmRateGroup.GENERATE, teacherId)).isFalse();

        var second = limiter(props(1, 10, 10, 1000, Duration.ofHours(24)), new MutableClock(Instant.EPOCH));
        assertThat(second.tryAcquire(LlmRateGroup.GENERATE, teacherId)).isTrue();
    }

    private static LlmRateLimiter limiter(LlmRateLimitProperties properties, Clock clock) {
        return new LlmRateLimiter(properties, clock, new SimpleMeterRegistry());
    }

    private static LlmRateLimitProperties props(int generate, int translate, int validate, int global,
            Duration window) {
        var properties = new LlmRateLimitProperties();
        properties.setGenerate(generate);
        properties.setTranslate(translate);
        properties.setValidate(validate);
        properties.setGlobal(global);
        properties.setWindow(window);
        return properties;
    }

    private static final class MutableClock extends Clock {

        private Instant instant;

        private ZoneId zone = ZoneOffset.UTC;

        private MutableClock(Instant instant) {
            this.instant = instant;
        }

        void advance(Duration duration) {
            instant = instant.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return zone;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            this.zone = zone;
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
