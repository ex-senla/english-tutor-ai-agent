package com.hydroyura.eta.chatbot.infrastructure.bot.e2e;

import com.hydroyura.eta.BotEnabledIntegrationTestBase;
import com.hydroyura.eta.chatbot.application.statemachine.StateMachine;
import com.hydroyura.eta.chatbot.infrastructure.bot.EnglishTutorBot;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * База in-process E2E-тестов бота: реальный {@code EnglishTutorBot} и его коллабораторы на
 * реальном Testcontainers PostgreSQL, исходящие вызовы перехвачены {@code @Primary}-моком
 * {@code ResponseSender}, LLM-порты и app-овый {@code BotInitializer} замоканы базой
 * {@link BotEnabledIntegrationTestBase}.
 */
public abstract class BotE2eTestBase extends BotEnabledIntegrationTestBase {

    protected static final Long CHAT_ID = 777L;

    @Autowired
    protected EnglishTutorBot bot;

    @Autowired
    protected StateMachine stateMachine;

    protected BotTester botTester;

    protected OutgoingCallsRecorder outgoingCallsRecorder;

    @BeforeEach
    void prepareTester() throws Exception {
        outgoingCallsRecorder = new OutgoingCallsRecorder();
        outgoingCallsRecorder.install(responseSender);
        botTester = tester(CHAT_ID);
    }

    protected BotTester tester(Long chatId) {
        return new BotTester(bot, responseSender, new BotDbInspector(jdbcTemplate), chatId, outgoingCallsRecorder,
                stateMachine);
    }
}
