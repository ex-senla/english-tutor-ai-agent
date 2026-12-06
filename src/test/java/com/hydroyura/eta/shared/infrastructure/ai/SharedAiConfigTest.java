package com.hydroyura.eta.shared.infrastructure.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.ai.chat.client.advisor.api.Advisor;

class SharedAiConfigTest {

    private static final String EXACT_PROMPT =
            "You are a professional English tutor AI. Respond only with valid JSON objects, no other text.";

    @Test
    void shouldBuildSingleChatClientWithUnchangedContract() {
        ChatClient.Builder builder = mock(ChatClient.Builder.class);
        ChatClient chatClient = mock(ChatClient.class);

        when(builder.defaultSystem(EXACT_PROMPT)).thenReturn(builder);
        when(builder.defaultAdvisors(any(Advisor[].class))).thenReturn(builder);
        when(builder.build()).thenReturn(chatClient);

        ChatClient result = new AiConfig().chatClient(builder);

        assertThat(result).isSameAs(chatClient);
        verify(builder).defaultSystem(EXACT_PROMPT);
        verify(builder).build();

        ArgumentCaptor<Advisor[]> advisorsCaptor = ArgumentCaptor.forClass(Advisor[].class);
        verify(builder).defaultAdvisors(advisorsCaptor.capture());
        Advisor[] advisors = advisorsCaptor.getValue();
        assertThat(advisors).hasSize(1);
        assertThat(advisors[0]).isInstanceOf(SimpleLoggerAdvisor.class);
    }
}
