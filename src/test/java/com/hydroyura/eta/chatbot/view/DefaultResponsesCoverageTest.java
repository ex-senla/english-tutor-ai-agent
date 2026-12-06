package com.hydroyura.eta.chatbot.view;

import com.hydroyura.eta.PostgresIntegrationTestBase;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

class DefaultResponsesCoverageTest extends PostgresIntegrationTestBase {

    @Autowired
    private Map<ChatState, ActionResult> defaultResponses;

    @Test
    void everyChatStateShouldHaveDefaultResponse() {
        for (var state : ChatState.values()) {
            assertThat(defaultResponses.get(state))
                    .as("Default response for state %s", state)
                    .isNotNull();
        }
    }
}
