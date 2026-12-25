package com.hydroyura.eta.chatbot.application.config;

import com.hydroyura.eta.chatbot.application.config.properties.ChatbotExerciseGenerationProperties;
import com.hydroyura.eta.chatbot.application.config.properties.ChatbotPaginationProperties;
import com.hydroyura.eta.chatbot.application.config.properties.ChatbotReviewProperties;
import com.hydroyura.eta.chatbot.application.config.properties.ChatbotSearchProperties;
import com.hydroyura.eta.chatbot.application.config.properties.ChatbotVideoProperties;
import com.hydroyura.eta.chatbot.application.notification.BotNotifier;
import com.hydroyura.eta.chatbot.application.progress.ProgressPeriods;
import com.hydroyura.eta.chatbot.application.ratelimit.LlmRateLimitProperties;
import com.hydroyura.eta.chatbot.application.ratelimit.LlmRateLimiter;
import com.hydroyura.eta.chatbot.application.statemachine.StateMachine;
import com.hydroyura.eta.chatbot.application.statemachine.TransitionRegistrar;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.action.UnmatchedButtonResponder;
import com.hydroyura.eta.chatbot.domain.action.UnmatchedCommandResponder;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties({ChatbotSearchProperties.class,
        ChatbotPaginationProperties.class,
        ChatbotExerciseGenerationProperties.class,
        ChatbotReviewProperties.class,
        ChatbotVideoProperties.class,
        LlmRateLimitProperties.class})
public class StateMachineConfig {

    @Bean
    public BotNotifier noOpBotNotifier() {
        return (chatId, text) -> {
            // no-op для контекстов без Telegram
        };
    }

    @Bean
    public Clock llmRateLimitClock() {
        return Clock.systemUTC();
    }

    @Bean
    public ProgressPeriods progressPeriods(Clock clock) {
        return new ProgressPeriods(clock, ZoneId.systemDefault());
    }

    @Bean
    public LlmRateLimiter llmRateLimiter(LlmRateLimitProperties properties, Clock clock, MeterRegistry meterRegistry) {
        return new LlmRateLimiter(properties, clock, meterRegistry);
    }

    @Bean
    public StateMachine stateMachine(Map<ChatState, ActionResult> defaultResponses,
            UnmatchedCommandResponder unmatchedCommandResponder,
            UnmatchedButtonResponder unmatchedButtonResponder,
            List<TransitionRegistrar> transitionRegistrars) {
        StateMachine stateMachine = new StateMachine(defaultResponses, unmatchedCommandResponder,
                unmatchedButtonResponder);

        transitionRegistrars.forEach(registrar -> registrar.register(stateMachine));

        if (!stateMachine.isReady()) {
            throw new IllegalStateException("State machine is not ready after registering all transitions");
        }

        return stateMachine;
    }
}
