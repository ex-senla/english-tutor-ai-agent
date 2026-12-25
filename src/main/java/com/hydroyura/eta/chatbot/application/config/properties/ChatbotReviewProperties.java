package com.hydroyura.eta.chatbot.application.config.properties;

import lombok.Getter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Настройки режима «Повторение» (issue #102, design D10/D11): максимальное число due-слов,
 * отбираемых в упражнение «на повторение» ({@code eta.chatbot.review.max-words}, default 10, ≥ 1).
 */
@Getter
@ConfigurationProperties(prefix = "eta.chatbot.review")
public class ChatbotReviewProperties {

    private int maxWords = 10;

    public void setMaxWords(int maxWords) {
        if (maxWords < 1) {
            throw new IllegalArgumentException(
                    "eta.chatbot.review.max-words must be at least 1, was " + maxWords);
        }
        this.maxWords = maxWords;
    }
}
