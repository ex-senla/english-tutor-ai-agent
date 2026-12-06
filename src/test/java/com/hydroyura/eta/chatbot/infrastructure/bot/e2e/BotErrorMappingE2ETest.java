package com.hydroyura.eta.chatbot.infrastructure.bot.e2e;

import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.dictionary.domain.word.exception.WordDomainException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/**
 * E2E-регрессия issue #70: доменное исключение из порта другого модуля не покидает конвейер,
 * пользователь получает единое уведомление {@code Messages.UNEXPECTED_ERROR}, состояние чата
 * не изменяется.
 */
class BotErrorMappingE2ETest extends BotE2eTestBase {

    @Test
    void shouldNotifyUnexpectedErrorWhenWordTranslatorThrowsDomainException() {
        reachInLesson();
        when(wordTranslator.suggestPosAndTranslations("apple"))
                .thenThrow(new WordDomainException("translator unavailable"));
        botTester.reset();

        botTester.text("apple");

        assertThat(botTester.lastMessage().text()).isEqualTo(Messages.UNEXPECTED_ERROR);
        assertThat(botTester.lastMessage().text()).doesNotContain("translator unavailable");
        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
        assertThat(botTester.count("word_info")).isZero();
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
}
