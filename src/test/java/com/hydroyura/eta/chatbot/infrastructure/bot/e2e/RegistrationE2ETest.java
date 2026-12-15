package com.hydroyura.eta.chatbot.infrastructure.bot.e2e;

import org.junit.jupiter.api.Test;

import static com.hydroyura.eta.chatbot.view.Messages.ENTER_YOUR_NAME;
import static com.hydroyura.eta.chatbot.view.Messages.ONBOARDING_REVIEW;
import static org.assertj.core.api.Assertions.assertThat;

class RegistrationE2ETest extends BotE2eTestBase {

    @Test
    void shouldRegisterTeacher() {
        botTester.command("/register");

        assertThat(botTester.chatState()).isEqualTo("AWAITING_REGISTRATION_NAME");
        assertThat(botTester.messages()).hasSize(1);
        assertThat(botTester.messages().get(0).text()).isEqualTo(ENTER_YOUR_NAME);

        botTester.text("Иван");

        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        var last = botTester.lastMessage();
        assertThat(last.keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(last.text()).contains("Главное меню");
        assertThat(last.replyButtons()).isEmpty();
        assertThat(botTester.liveInlineMenuId()).isEqualTo(last.messageId());
        assertThat(botTester.chatContextDecoded()).containsEntry("activeInlineMenuId", last.messageId());
        assertThat(botTester.count("teacher")).isEqualTo(1);
    }

    @Test
    void shouldPersistTeacherRow() {
        botTester.command("/register");
        botTester.text("Иван");

        var teachers = botTester.rows("teacher");
        assertThat(teachers).hasSize(1);
        assertThat(teachers.get(0).get("name")).isEqualTo("Иван");

        var identifiers = botTester.rows("teacher_identifier");
        assertThat(identifiers).hasSize(1);
        assertThat(identifiers.get(0).get("identifier_value")).isEqualTo(CHAT_ID.toString());
    }

    @Test
    void shouldShowOnboardingReviewExactlyOnceAfterNameAndPersistFlag() {
        botTester.command("/register");
        botTester.reset();

        botTester.text("Иван");

        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(botTester.messagesExcludingReplyKeyboardRemoval()).hasSize(1);
        var message = botTester.lastMessage();
        assertThat(message.text()).contains(ONBOARDING_REVIEW).contains("Главное меню");
        assertThat(message.keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(message.replyButtons()).isEmpty();
        assertThat(botTester.liveInlineMenuId()).isEqualTo(message.messageId());

        var teachers = botTester.rows("teacher");
        assertThat(teachers).hasSize(1);
        assertThat(teachers.get(0).get("onboarding_completed")).isEqualTo(true);
    }

    @Test
    void shouldNotRepeatOnboardingReviewOnStartAndHelp() {
        register();

        botTester.reset();
        botTester.command("/start");
        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(botTester.lastMessage().text()).doesNotContain(ONBOARDING_REVIEW);

        botTester.reset();
        botTester.command("/help");
        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(botTester.lastMessage().text()).doesNotContain(ONBOARDING_REVIEW);
    }

    private void register() {
        botTester.command("/register");
        botTester.text("Иван");
    }
}
