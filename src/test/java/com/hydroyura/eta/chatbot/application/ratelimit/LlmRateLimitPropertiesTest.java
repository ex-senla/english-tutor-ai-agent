package com.hydroyura.eta.chatbot.application.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class LlmRateLimitPropertiesTest {

    @Test
    void shouldApplyDefaultLimits() {
        var properties = new LlmRateLimitProperties();

        assertThat(properties.getGenerate()).isEqualTo(50);
        assertThat(properties.getTranslate()).isEqualTo(300);
        assertThat(properties.getValidate()).isEqualTo(30);
        assertThat(properties.getGlobal()).isEqualTo(5000);
        assertThat(properties.getWindow()).isEqualTo(Duration.ofHours(24));
    }
}
