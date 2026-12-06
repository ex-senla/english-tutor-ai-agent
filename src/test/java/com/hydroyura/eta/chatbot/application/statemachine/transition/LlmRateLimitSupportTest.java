package com.hydroyura.eta.chatbot.application.statemachine.transition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.hydroyura.eta.chatbot.application.ratelimit.LlmRateGroup;
import com.hydroyura.eta.chatbot.application.ratelimit.LlmRateLimiter;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import org.junit.jupiter.api.Test;

class LlmRateLimitSupportTest {

    @Test
    void shouldResolveActingTeacherAndDelegateToLimiter() {
        var resolver = mock(ActingTeacherResolver.class);
        var limiter = mock(LlmRateLimiter.class);
        var support = new LlmRateLimitSupport(resolver, limiter);

        var chat = Chat.ofDefaults(new ChatId(1L));
        var teacherId = TeacherId.generate();
        when(resolver.actingTeacherId(chat, 1L)).thenReturn(teacherId);
        when(limiter.tryAcquire(LlmRateGroup.GENERATE, teacherId)).thenReturn(true);

        assertThat(support.allowed(chat, 1L, LlmRateGroup.GENERATE)).isTrue();

        verify(resolver).actingTeacherId(chat, 1L);
        verify(limiter).tryAcquire(LlmRateGroup.GENERATE, teacherId);
    }

    @Test
    void shouldReturnFalseWhenLimiterRejects() {
        var resolver = mock(ActingTeacherResolver.class);
        var limiter = mock(LlmRateLimiter.class);
        var support = new LlmRateLimitSupport(resolver, limiter);

        var chat = Chat.ofDefaults(new ChatId(1L));
        var teacherId = TeacherId.generate();
        when(resolver.actingTeacherId(chat, 1L)).thenReturn(teacherId);
        when(limiter.tryAcquire(LlmRateGroup.TRANSLATE, teacherId)).thenReturn(false);

        assertThat(support.allowed(chat, 1L, LlmRateGroup.TRANSLATE)).isFalse();
    }
}
