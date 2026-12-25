package com.hydroyura.eta.chatbot.application.config.properties;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ChatbotReviewPropertiesTest {

    @Test
    void shouldHaveDefaultMaxWords() {
        assertThat(new ChatbotReviewProperties().getMaxWords()).isEqualTo(10);
    }

    @Test
    void shouldOverrideMaxWords() {
        var properties = new ChatbotReviewProperties();
        properties.setMaxWords(3);

        assertThat(properties.getMaxWords()).isEqualTo(3);
    }

    @Test
    void shouldBindMaxWordsWithRelaxedBinding() {
        var source = new MapConfigurationPropertySource(Map.of("eta.chatbot.review.max-words", "5"));

        var properties = new Binder(source)
                .bind("eta.chatbot.review", Bindable.of(ChatbotReviewProperties.class)).get();

        assertThat(properties.getMaxWords()).isEqualTo(5);
    }

    @Test
    void shouldRejectMaxWordsBelowOne() {
        var properties = new ChatbotReviewProperties();

        assertThatThrownBy(() -> properties.setMaxWords(0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("max-words");
        assertThatThrownBy(() -> properties.setMaxWords(-3))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
