package com.hydroyura.eta.chatbot.application.statemachine.transition;

import com.hydroyura.eta.chatbot.application.ratelimit.LlmRateGroup;
import com.hydroyura.eta.chatbot.application.ratelimit.LlmRateLimiter;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import java.util.Objects;
import org.springframework.stereotype.Component;

/**
 * Guard-обёртка проверки лимита LLM-вызовов в переходах чатбота.
 *
 * <p>Резолвит действующего учителя через {@link ActingTeacherResolver} (имперсонация расходует
 * bucket действующего учителя, а не админа) и вызывает {@link LlmRateLimiter#tryAcquire}.</p>
 */
@Component
public final class LlmRateLimitSupport {

    private final ActingTeacherResolver actingTeacherResolver;

    private final LlmRateLimiter rateLimiter;

    public LlmRateLimitSupport(ActingTeacherResolver actingTeacherResolver, LlmRateLimiter rateLimiter) {
        this.actingTeacherResolver = Objects.requireNonNull(actingTeacherResolver,
                "actingTeacherResolver must not be null");
        this.rateLimiter = Objects.requireNonNull(rateLimiter, "rateLimiter must not be null");
    }

    /**
     * Проверяет (и при разрешении потребляет) лимит группы {@code group} для действующего учителя.
     */
    public boolean allowed(Chat chat, Long chatId, LlmRateGroup group) {
        Objects.requireNonNull(chat, "chat must not be null");
        Objects.requireNonNull(chatId, "chatId must not be null");
        Objects.requireNonNull(group, "group must not be null");

        var teacherId = actingTeacherResolver.actingTeacherId(chat, chatId);
        return rateLimiter.tryAcquire(group, teacherId);
    }
}
