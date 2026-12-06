package com.hydroyura.eta.support.infrastructure.metrics;

import com.hydroyura.eta.support.domain.thread.SupportThreadRepository;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import java.util.Objects;

/**
 * Экспортирует gauge {@code eta.support.queue.awaiting.admin} — число OPEN-тредов
 * поддержки, ожидающих ответа администратора (последнее сообщение от TEACHER).
 *
 * <p>Значение читается из репозитория на каждый скрейп Prometheus (supplier без кэша),
 * поэтому всегда соответствует БД на момент опроса.</p>
 */
public class SupportQueueMetrics implements MeterBinder {

    private static final String GAUGE_NAME = "eta.support.queue.awaiting.admin";

    private final SupportThreadRepository repository;

    public SupportQueueMetrics(SupportThreadRepository repository) {
        this.repository = Objects.requireNonNull(repository, "repository must not be null");
    }

    @Override
    public void bindTo(MeterRegistry registry) {
        Gauge.builder(GAUGE_NAME, repository, SupportQueueMetrics::awaitingAdmin)
                .description("Number of OPEN support threads whose last message is from TEACHER")
                .register(registry);
    }

    private static double awaitingAdmin(SupportThreadRepository repository) {
        return repository.countOpenAwaitingAdmin();
    }
}
