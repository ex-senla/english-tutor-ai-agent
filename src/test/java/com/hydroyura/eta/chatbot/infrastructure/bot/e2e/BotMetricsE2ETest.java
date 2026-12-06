package com.hydroyura.eta.chatbot.infrastructure.bot.e2e;

import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

class BotMetricsE2ETest extends BotE2eTestBase {

    @Autowired
    private MeterRegistry meterRegistry;

    @Test
    void shouldExposeBotMetricsAndIncrementOnReceivedUpdate() {
        var heartbeat = meterRegistry.find("eta.bot.polling.heartbeat").gauge();
        assertThat(heartbeat).isNotNull();

        var updatesBefore = meterRegistry.get("eta.bot.updates.received").functionCounter().count();
        var epochBefore = meterRegistry.get("eta.bot.last.update.epoch").gauge().value();

        botTester.sticker();

        var updatesAfter = meterRegistry.get("eta.bot.updates.received").functionCounter().count();
        var epochAfter = meterRegistry.get("eta.bot.last.update.epoch").gauge().value();

        assertThat(updatesAfter).isEqualTo(updatesBefore + 1);
        assertThat(epochAfter).isGreaterThanOrEqualTo(epochBefore);
    }
}
