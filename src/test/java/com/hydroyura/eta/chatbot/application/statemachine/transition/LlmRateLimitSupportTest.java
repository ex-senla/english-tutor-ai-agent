package com.hydroyura.eta.chatbot.application.statemachine.transition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.hydroyura.eta.chatbot.application.ratelimit.LlmRateGroup;
import com.hydroyura.eta.chatbot.application.ratelimit.LlmRateLimiter;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import java.lang.reflect.Method;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

class LlmRateLimitSupportTest {

    @Test
    void shouldResolveTeacherByChatIdAndDelegateToLimiter() {
        var resolver = mock(ChatTeacherResolver.class);
        var limiter = mock(LlmRateLimiter.class);
        var support = new LlmRateLimitSupport(resolver, limiter);

        var teacherId = TeacherId.generate();
        when(resolver.teacherId(1L)).thenReturn(teacherId);
        when(limiter.tryAcquire(LlmRateGroup.GENERATE, teacherId)).thenReturn(true);

        assertThat(support.allowed(1L, LlmRateGroup.GENERATE)).isTrue();

        verify(resolver).teacherId(1L);
        verify(limiter).tryAcquire(LlmRateGroup.GENERATE, teacherId);
        verifyNoMoreInteractions(resolver);
    }

    @Test
    void shouldReturnFalseWhenLimiterRejects() {
        var resolver = mock(ChatTeacherResolver.class);
        var limiter = mock(LlmRateLimiter.class);
        var support = new LlmRateLimitSupport(resolver, limiter);

        var teacherId = TeacherId.generate();
        when(resolver.teacherId(1L)).thenReturn(teacherId);
        when(limiter.tryAcquire(LlmRateGroup.TRANSLATE, teacherId)).thenReturn(false);

        assertThat(support.allowed(1L, LlmRateGroup.TRANSLATE)).isFalse();
    }

    @Test
    void allowedShouldAcceptOnlyChatIdAndGroupWithoutChatParameter() {
        var allowed = Arrays.stream(LlmRateLimitSupport.class.getDeclaredMethods())
                .filter(method -> method.getName().equals("allowed"))
                .toList();

        assertThat(allowed).hasSize(1);
        Method method = allowed.get(0);
        assertThat(method.getParameterTypes()).containsExactly(Long.class, LlmRateGroup.class);
    }
}
