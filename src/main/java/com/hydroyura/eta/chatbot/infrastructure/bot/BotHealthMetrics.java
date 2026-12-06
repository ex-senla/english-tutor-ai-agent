package com.hydroyura.eta.chatbot.infrastructure.bot;

import io.micrometer.core.instrument.FunctionCounter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import java.time.Instant;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.telegram.telegrambots.meta.generics.BotSession;

/**
 * Health-метрики long-polling Telegram-бота (экспортируются только при
 * {@code telegram.bot.enabled=true}):
 * <ul>
 * <li>{@code eta.bot.polling.heartbeat} — 1, пока сессия long-polling запущена, иначе 0;</li>
 * <li>{@code eta.bot.updates.received} — счётчик полученных апдейтов (всех, включая
 * необрабатываемые);</li>
 * <li>{@code eta.bot.last.update.epoch} — epoch-время (в секундах) последнего апдейта.</li>
 * </ul>
 */
@Component
@ConditionalOnProperty(name = "telegram.bot.enabled", havingValue = "true", matchIfMissing = true)
public class BotHealthMetrics implements MeterBinder {

    private static final String HEARTBEAT = "eta.bot.polling.heartbeat";

    private static final String UPDATES_RECEIVED = "eta.bot.updates.received";

    private static final String LAST_UPDATE_EPOCH = "eta.bot.last.update.epoch";

    private final AtomicReference<BotSession> session = new AtomicReference<>();

    private final AtomicLong updatesReceived = new AtomicLong();

    private final AtomicLong lastUpdateEpoch = new AtomicLong(Instant.now().getEpochSecond());

    public void sessionStarted(BotSession botSession) {
        this.session.set(Objects.requireNonNull(botSession, "botSession must not be null"));
    }

    public void updateReceived() {
        updatesReceived.incrementAndGet();
        lastUpdateEpoch.set(Instant.now().getEpochSecond());
    }

    @Override
    public void bindTo(MeterRegistry registry) {
        Gauge.builder(HEARTBEAT, this, BotHealthMetrics::heartbeat)
                .description("Whether the Telegram long-polling session is running (1) or stopped (0)")
                .register(registry);

        Gauge.builder(LAST_UPDATE_EPOCH, this, BotHealthMetrics::lastUpdateEpochSeconds)
                .baseUnit("seconds")
                .description("Epoch seconds of the last received Telegram update")
                .register(registry);

        FunctionCounter.builder(UPDATES_RECEIVED, this, BotHealthMetrics::updatesReceivedCount)
                .description("Total number of Telegram updates received")
                .register(registry);
    }

    private double heartbeat() {
        var current = session.get();
        return current != null && current.isRunning() ? 1 : 0;
    }

    private double lastUpdateEpochSeconds() {
        return lastUpdateEpoch.get();
    }

    private double updatesReceivedCount() {
        return updatesReceived.get();
    }
}
