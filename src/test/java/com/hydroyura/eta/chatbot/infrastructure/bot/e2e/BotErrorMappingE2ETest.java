package com.hydroyura.eta.chatbot.infrastructure.bot.e2e;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.hydroyura.eta.chatbot.infrastructure.bot.EnglishTutorBot;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.dictionary.api.word.WordPosTranslations;
import com.hydroyura.eta.shared.api.DomainException;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

/**
 * E2E-регрессия issue #70: доменное исключение из порта другого модуля не покидает конвейер,
 * пользователь получает единое уведомление {@code Messages.UNEXPECTED_ERROR}, состояние чата
 * не изменяется.
 *
 * <p>Расширено issue #134: индикатор «⏳ Перевожу…» удаляется до отправки
 * {@code UNEXPECTED_ERROR} (и при исключении перехода, и при неизвестном payload части речи).</p>
 */
class BotErrorMappingE2ETest extends BotE2eTestBase {

    private ListAppender<ILoggingEvent> appender;

    @BeforeEach
    void attachBotLog() {
        appender = new ListAppender<>();
        appender.start();
        botLogger().addAppender(appender);
    }

    @AfterEach
    void detachBotLog() {
        botLogger().detachAppender(appender);
    }

    @Test
    void shouldNotifyUnexpectedErrorWhenWordTranslatorThrowsDomainException() {
        reachInLesson();
        when(wordTranslator.suggestPosAndTranslations("apple"))
                .thenThrow(new DomainException("translator unavailable") {
                });
        botTester.reset();

        botTester.text("apple");

        assertThat(botTester.lastMessage().text()).isEqualTo(Messages.UNEXPECTED_ERROR);
        assertThat(botTester.lastMessage().text()).doesNotContain("translator unavailable");
        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
        assertThat(botTester.count("word_info")).isZero();
        assertIndicatorDeletedBeforeUnexpectedError();
    }

    @Test
    void shouldNotifyUnexpectedErrorWhenWordTranslatorThrowsUnexpectedException() {
        reachInLesson();
        when(wordTranslator.suggestPosAndTranslations("apple"))
                .thenThrow(new IllegalStateException("translator crashed"));
        botTester.reset();

        botTester.text("apple");

        assertThat(botTester.lastMessage().text()).isEqualTo(Messages.UNEXPECTED_ERROR);
        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
        assertThat(botTester.count("word_info")).isZero();
        assertIndicatorDeletedBeforeUnexpectedError();
    }

    @Test
    void shouldDeleteIndicatorBeforeUnexpectedErrorWhenTranslateThrows() {
        reachInLesson();
        when(wordTranslator.suggestPosAndTranslations("apple"))
                .thenReturn(new WordPosTranslations(null, List.of()));
        botTester.text("apple");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_POS");
        var posMenuId = botTester.liveInlineMenuId();
        assertThat(posMenuId).isNotNull();

        doThrow(new DomainException("translator unavailable") {
        }).when(wordTranslator).translate(any());
        botTester.reset();

        botTester.callback(posMenuId, "pos:noun");

        assertThat(botTester.chatState()).isEqualTo("AWAITING_POS");
        assertThat(botTester.lastMessage().text()).isEqualTo(Messages.UNEXPECTED_ERROR);
        assertThat(botTester.count("word_info")).isZero();
        assertThat(botTester.liveInlineMenuId()).isEqualTo(posMenuId);
        assertIndicatorDeletedBeforeUnexpectedError();

        doThrow(new IllegalStateException("translator crashed")).when(wordTranslator).translate(any());
        botTester.reset();

        botTester.callback(posMenuId, "pos:noun");

        assertThat(botTester.chatState()).isEqualTo("AWAITING_POS");
        assertThat(botTester.lastMessage().text()).isEqualTo(Messages.UNEXPECTED_ERROR);
        assertThat(botTester.liveInlineMenuId()).isEqualTo(posMenuId);
        assertIndicatorDeletedBeforeUnexpectedError();
    }

    @Test
    void shouldDeleteIndicatorBeforeUnexpectedErrorOnUnknownPosPayload() {
        reachInLesson();
        when(wordTranslator.suggestPosAndTranslations("apple"))
                .thenReturn(new WordPosTranslations(null, List.of()));
        botTester.text("apple");
        var posMenuId = botTester.liveInlineMenuId();
        assertThat(posMenuId).isNotNull();
        botTester.reset();

        botTester.callback(posMenuId, "pos:bogus");

        assertThat(botTester.chatState()).isEqualTo("AWAITING_POS");
        assertThat(botTester.lastMessage().text()).isEqualTo(Messages.UNEXPECTED_ERROR);
        assertIndicatorDeletedBeforeUnexpectedError();
        assertThat(appender.list).anyMatch(event -> event.getLevel() == Level.ERROR
                && event.getFormattedMessage().contains("chatId=777"));
    }

    private void assertIndicatorDeletedBeforeUnexpectedError() {
        var indicator = singleTranslatingIndicator();
        assertThat(deletedMessageIds()).containsExactly(indicator.messageId());
        assertThat(callIndex(call -> call instanceof BotCall.DeletedMessage deleted
                && deleted.messageId() == indicator.messageId()))
                .isLessThan(callIndex(call -> call instanceof BotCall.SentMessage sent
                        && Messages.UNEXPECTED_ERROR.equals(sent.text())));
        assertTranslatingIndicatorRemoved();
    }

    private void reachInLesson() {
        botTester.command("/register");
        botTester.text("Иван");

        botTester.button(Buttons.NEW_STUDENT);
        botTester.text("Иван");
        botTester.callback("level:B1");

        botTester.command("/list");
        botTester.callback("student:" + studentId());
        botTester.callback("action:startlesson");
    }

    private String studentId() {
        return botTester.rows("student").get(0).get("id").toString();
    }

    private static Logger botLogger() {
        return (Logger) LoggerFactory.getLogger(EnglishTutorBot.class);
    }
}
