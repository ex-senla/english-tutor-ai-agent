package com.hydroyura.eta;

import com.hydroyura.eta.chatbot.infrastructure.bot.BotInitializer;
import com.hydroyura.eta.chatbot.infrastructure.bot.CommandMenuSender;
import com.hydroyura.eta.chatbot.infrastructure.bot.ResponseSender;
import com.hydroyura.eta.dictionary.api.word.WordTranslator;
import com.hydroyura.eta.exercise.application.port.CustomTopicValidator;
import com.hydroyura.eta.exercise.application.port.ExerciseLlmClient;
import org.junit.jupiter.api.BeforeEach;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * Промежуточная база bot-e2e: реальный {@code EnglishTutorBot} и конвейер на разделяемом
 * Testcontainers-PostgreSQL, исходящие вызовы перехвачены {@code @Primary}-моком порта
 * {@link ResponseSender} при сохранении реального
 * {@link com.hydroyura.eta.chatbot.infrastructure.bot.TelegramResponseSender}.
 *
 * <p>Свойства бота задаются через {@code @TestPropertySource} (наследуется и перекрывает
 * свойства {@code @SpringBootTest} по ключу), без переобъявления {@code @SpringBootTest}
 * (в этом стеке свойства подкласса затеняют список суперкласса целиком). Локальное пустое
 * {@code @ContextConfiguration} включает детекцию nested-конфигураций этого класса в Spring 7.</p>
 */
@TestPropertySource(properties = {
        "telegram.bot.enabled=true",
        "telegrambots.enabled=false",
        // PR-4: длинный ревью в ActiveInlineMenuE2ETest (longDraft) разбивает сообщения Telegram —
        // пункты намеренно длиннее дефолтного лимита B1; валидатор длины покрыт unit-тестами отдельно.
        "eta.exercise.generation.max-sentence-words.b1=300"
})
@ContextConfiguration
public abstract class BotEnabledIntegrationTestBase extends PostgresIntegrationTestBase {

    @MockitoBean
    protected BotInitializer botInitializer;

    @MockitoBean
    protected WordTranslator wordTranslator;

    @MockitoBean
    protected ExerciseLlmClient exerciseLlmClient;

    @MockitoBean
    protected CustomTopicValidator customTopicValidator;

    @Autowired
    protected ResponseSender responseSender;

    @Autowired
    protected CommandMenuSender commandMenuSender;

    @BeforeEach
    void resetMocks() {
        Mockito.reset(botInitializer, wordTranslator, exerciseLlmClient, customTopicValidator, responseSender,
                commandMenuSender);
    }

    @TestConfiguration
    static class OutgoingMockConfig {

        @Bean
        @Primary
        ResponseSender responseSender() {
            return Mockito.mock(ResponseSender.class, "botE2eResponseSender");
        }

        @Bean
        @Primary
        CommandMenuSender commandMenuSender() {
            return Mockito.mock(CommandMenuSender.class, "botE2eCommandMenuSender");
        }
    }
}
