package com.hydroyura.eta.chatbot.infrastructure.bot;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.telegram.telegrambots.meta.generics.BotSession;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BotHealthMetricsTest {

    private BotHealthMetrics metrics;

    private SimpleMeterRegistry meterRegistry;

    @BeforeEach
    void setUp() {
        metrics = new BotHealthMetrics();
        meterRegistry = new SimpleMeterRegistry();
        metrics.bindTo(meterRegistry);
    }

    @Test
    void shouldReportZeroHeartbeatWithoutSession() {
        assertThat(heartbeat()).isZero();
    }

    @Test
    void shouldReportOneHeartbeatWhenSessionRunning() {
        var session = mock(BotSession.class);
        when(session.isRunning()).thenReturn(true);

        metrics.sessionStarted(session);

        assertThat(heartbeat()).isEqualTo(1);
    }

    @Test
    void shouldReportZeroHeartbeatWhenSessionStopped() {
        var session = mock(BotSession.class);
        when(session.isRunning()).thenReturn(false);

        metrics.sessionStarted(session);

        assertThat(heartbeat()).isZero();
    }

    @Test
    void shouldIncrementUpdatesCounterAndRefreshEpoch() {
        var beforeEpoch = epochSeconds();
        assertThat(updatesCount()).isZero();

        metrics.updateReceived();

        assertThat(updatesCount()).isEqualTo(1);
        assertThat(epochSeconds()).isGreaterThanOrEqualTo(beforeEpoch);
        assertThat(epochSeconds()).isLessThanOrEqualTo(Instant.now().getEpochSecond());
    }

    private double heartbeat() {
        return meterRegistry.get("eta.bot.polling.heartbeat").gauge().value();
    }

    private double epochSeconds() {
        return meterRegistry.get("eta.bot.last.update.epoch").gauge().value();
    }

    private double updatesCount() {
        return meterRegistry.get("eta.bot.updates.received").functionCounter().count();
    }
}
