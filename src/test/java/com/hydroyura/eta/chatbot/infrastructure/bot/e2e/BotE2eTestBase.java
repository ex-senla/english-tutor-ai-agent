package com.hydroyura.eta.chatbot.infrastructure.bot.e2e;

import com.hydroyura.eta.BotEnabledIntegrationTestBase;
import com.hydroyura.eta.chatbot.application.statemachine.StateMachine;
import com.hydroyura.eta.chatbot.infrastructure.bot.EnglishTutorBot;
import com.hydroyura.eta.chatbot.view.Messages;
import java.util.List;
import java.util.function.Predicate;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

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

    /**
     * Отправленные сообщения-индикаторы перевода слова («⏳ Перевожу…») в порядке вызова.
     */
    protected List<BotCall.SentMessage> translatingIndicators() {
        return botTester.messages().stream()
                .filter(message -> Messages.TRANSLATING_WORD.equals(message.text()))
                .toList();
    }

    /**
     * Единственный отправленный индикатор перевода слова в апдейте (падает, если их ноль или больше
     * одного).
     */
    protected BotCall.SentMessage singleTranslatingIndicator() {
        var indicators = translatingIndicators();
        assertThat(indicators).as("ровно один индикатор перевода слова").hasSize(1);
        return indicators.get(0);
    }

    /**
     * Удалённые id сообщений в порядке вызова.
     */
    protected List<Integer> deletedMessageIds() {
        return botTester.deletes().stream().map(BotCall.DeletedMessage::messageId).toList();
    }

    /**
     * Инвариант индикатора: каждый отправленный «⏳ Перевожу…» удалён и не является активным
     * inline-меню (issue #134, design D6).
     */
    protected void assertTranslatingIndicatorRemoved() {
        for (var indicator : translatingIndicators()) {
            assertThat(deletedMessageIds()).as("индикатор %s удалён", indicator.messageId())
                    .contains(indicator.messageId());
            assertThat(botTester.liveInlineMenuIds()).as("индикатор не активное inline-меню")
                    .doesNotContain(indicator.messageId());
        }
    }

    /**
     * Индекс первого вызова в перехваченной ленте, удовлетворяющего условию.
     */
    protected int callIndex(Predicate<BotCall> condition) {
        var calls = botTester.calls();
        for (var i = 0; i < calls.size(); i++) {
            if (condition.test(calls.get(i))) {
                return i;
            }
        }
        throw new AssertionError("No matching call in " + calls);
    }
}
