package com.hydroyura.eta.chatbot.application.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import com.hydroyura.eta.shared.api.LlmOperation;
import org.junit.jupiter.api.Test;

class LlmRateGroupTest {

    @Test
    void shouldMapOperationsToRateLimitGroups() {
        assertThat(LlmRateGroup.from(LlmOperation.GENERATE_EXERCISE)).isEqualTo(LlmRateGroup.GENERATE);
        assertThat(LlmRateGroup.from(LlmOperation.TRANSLATE_WORD)).isEqualTo(LlmRateGroup.TRANSLATE);
        assertThat(LlmRateGroup.from(LlmOperation.SUGGEST_POS_TRANSLATIONS)).isEqualTo(LlmRateGroup.TRANSLATE);
        assertThat(LlmRateGroup.from(LlmOperation.VALIDATE_TOPIC)).isEqualTo(LlmRateGroup.VALIDATE);
    }
}
