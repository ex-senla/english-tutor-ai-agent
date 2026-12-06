package com.hydroyura.eta.chatbot.application.config;

import com.hydroyura.eta.chatbot.application.config.properties.ChatbotExerciseGenerationProperties;
import com.hydroyura.eta.chatbot.application.config.properties.ChatbotPaginationProperties;
import com.hydroyura.eta.chatbot.application.config.properties.ChatbotSearchProperties;
import com.hydroyura.eta.chatbot.application.notification.BotNotifier;
import com.hydroyura.eta.chatbot.application.statemachine.StateMachine;
import com.hydroyura.eta.chatbot.application.statemachine.TransitionRegistrar;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;
import java.util.Map;

@Configuration
@EnableConfigurationProperties({ChatbotSearchProperties.class,
        ChatbotPaginationProperties.class,
        ChatbotExerciseGenerationProperties.class})
public class StateMachineConfig {

    @Bean
    public BotNotifier noOpBotNotifier() {
        return (chatId, text) -> {
            // no-op для контекстов без Telegram
        };
    }

    @Bean
    public StateMachine stateMachine(Map<ChatState, ActionResult> defaultResponses,
            List<TransitionRegistrar> transitionRegistrars) {
        StateMachine stateMachine = new StateMachine(defaultResponses);

        transitionRegistrars.forEach(registrar -> registrar.register(stateMachine));

        if (!stateMachine.isReady()) {
            throw new IllegalStateException("State machine is not ready after registering all transitions");
        }

        return stateMachine;
    }
}
