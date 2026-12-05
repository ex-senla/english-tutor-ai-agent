package com.hydroyura.eta.chatbot.infrastructure.bot.e2e;

import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Messages;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class NonTextUpdateE2ETest extends BotE2eTestBase {

    @Test
    void shouldSendHintAndKeepLessonStateOnNonTextUpdate() {
        register();
        addStudentViaMainMenu("Иван", "B1");
        botTester.command("/list");
        botTester.callback("student:" + studentId());
        botTester.callback("action:startlesson");
        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");

        var contextBefore = botTester.chatContext();
        var chatCountBefore = botTester.count("chat");
        var lessonCountBefore = botTester.count("lesson");
        botTester.reset();

        botTester.sticker();

        assertThat(botTester.messages()).hasSize(1);
        assertThat(botTester.lastMessage().text()).isEqualTo(Messages.PLEASE_SEND_TEXT);
        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
        assertThat(botTester.chatContext()).isEqualTo(contextBefore);
        assertThat(botTester.count("chat")).isEqualTo(chatCountBefore);
        assertThat(botTester.count("lesson")).isEqualTo(lessonCountBefore);
    }

    private void register() {
        botTester.command("/register");
        botTester.text("Иван");
    }

    private void addStudentViaMainMenu(String name, String levelCode) {
        botTester.button(Buttons.NEW_STUDENT);
        botTester.text(name);
        botTester.callback("level:" + levelCode);
    }

    private String studentId() {
        return botTester.rows("student").get(0).get("id").toString();
    }
}
