package com.hydroyura.eta.chatbot.application.statemachine.transition;

import com.hydroyura.eta.chatbot.application.ratelimit.LlmRateGroup;
import com.hydroyura.eta.chatbot.application.ratelimit.LlmRateLimiter;
import java.util.Objects;
import org.springframework.stereotype.Component;

/**
 * Guard-обёртка проверки лимита LLM-вызовов в переходах чатбота.
 *
 * <p>Резолвит учителя текущего Telegram-чата через {@link ChatTeacherResolver} и вызывает
 * {@link LlmRateLimiter#tryAcquire}.</p>
 */
@Component
public final class LlmRateLimitSupport {

    private final ChatTeacherResolver resolver;

    private final LlmRateLimiter rateLimiter;

    public LlmRateLimitSupport(ChatTeacherResolver resolver, LlmRateLimiter rateLimiter) {
        this.resolver = Objects.requireNonNull(resolver, "resolver must not be null");
        this.rateLimiter = Objects.requireNonNull(rateLimiter, "rateLimiter must not be null");
    }

    /**
     * Проверяет (и при разрешении потребляет) лимит группы {@code group} для учителя текущего чата.
     */
    public boolean allowed(Long chatId, LlmRateGroup group) {
        Objects.requireNonNull(chatId, "chatId must not be null");
        Objects.requireNonNull(group, "group must not be null");

        var teacherId = resolver.teacherId(chatId);
        return rateLimiter.tryAcquire(group, teacherId);
    }
}
