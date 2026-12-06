package com.hydroyura.eta.chatbot.infrastructure.bot;

import com.hydroyura.eta.PostgresIntegrationTestBase;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

class BotMetricsDisabledIntegrationTest extends PostgresIntegrationTestBase {

    @Autowired
    private MeterRegistry meterRegistry;

    @Test
    void shouldNotExposeBotMetricsWhenBotDisabled() {
        assertThat(meterRegistry.find("eta.bot.polling.heartbeat").gauge()).isNull();
        assertThat(meterRegistry.find("eta.bot.updates.received").functionCounter()).isNull();
        assertThat(meterRegistry.find("eta.bot.last.update.epoch").gauge()).isNull();
    }
}
