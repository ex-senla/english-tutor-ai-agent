package com.hydroyura.eta.chatbot.infrastructure.bot.e2e;

import com.hydroyura.eta.chatbot.view.Buttons;
import java.util.List;
import org.junit.jupiter.api.Test;

import static com.hydroyura.eta.chatbot.view.Messages.ALREADY_REGISTERED;
import static com.hydroyura.eta.chatbot.view.Messages.CANCELLED;
import static com.hydroyura.eta.chatbot.view.Messages.ENTER_YOUR_NAME;
import static com.hydroyura.eta.chatbot.view.Messages.ONBOARDING_REVIEW;
import static com.hydroyura.eta.chatbot.view.Messages.WELCOME;
import static org.assertj.core.api.Assertions.assertThat;

class RegistrationE2ETest extends BotE2eTestBase {

    private static final String MENU_TITLE = "🏠 Главное меню:";

    private static final String ONBOARDING_MESSAGE = ONBOARDING_REVIEW + "\n\n" + MENU_TITLE;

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
        assertThat(last.text()).isEqualTo(ONBOARDING_MESSAGE);
        assertThat(last.inlineButtons()).containsExactly(
                List.of(new BotButton(Buttons.LIST_STUDENT, "mainmenu:list"),
                        new BotButton(Buttons.NEW_STUDENT, "mainmenu:new")),
                List.of(new BotButton(Buttons.FIND_STUDENT, "mainmenu:find"),
                        new BotButton(Buttons.ACCOUNT, "mainmenu:account")),
                List.of(new BotButton(Buttons.LEARNING_VIDEOS, "videos:menu")));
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
        assertThat(message.text()).isEqualTo(ONBOARDING_MESSAGE);
        assertThat(message.keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(message.inlineButtons()).hasSize(3);
        assertThat(message.replyButtons()).isEmpty();
        assertThat(botTester.liveInlineMenuId()).isEqualTo(message.messageId());

        var teachers = botTester.rows("teacher");
        assertThat(teachers).hasSize(1);
        assertThat(teachers.get(0).get("onboarding_completed")).isEqualTo(true);
        assertThat(botTester.rows("teacher_identifier")).hasSize(1);
    }

    @Test
    void shouldNotRepeatOnboardingReviewOnStartButShowReferenceOnHelp() {
        register();

        botTester.reset();
        botTester.command("/start");
        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(botTester.lastMessage().text()).doesNotContain(ONBOARDING_REVIEW);

        botTester.reset();
        botTester.command("/help");
        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(botTester.lastMessage().text()).isEqualTo(ONBOARDING_REVIEW);
        assertThat(botTester.lastMessage().inlineButtons()).containsExactly(
                List.of(new BotButton(Buttons.LEARNING_VIDEOS, "videos:menu")),
                List.of(new BotButton("🔙 Назад", "mainmenu:main")));
    }

    @Test
    void cancelledRegistrationShouldAllowNewNamePromptWithoutTeacher() {
        botTester.command("/register");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_REGISTRATION_NAME");

        botTester.command("/cancel");

        assertThat(botTester.chatState()).isEqualTo("INITIAL");
        assertThat(botTester.lastMessage().text()).isEqualTo(CANCELLED + "\n\n" + WELCOME);
        assertThat(botTester.rows("teacher")).isEmpty();
        botTester.command("/register");
        assertThat(botTester.lastMessage().text()).isEqualTo(ENTER_YOUR_NAME);
        assertThat(botTester.chatState()).isEqualTo("AWAITING_REGISTRATION_NAME");
        assertThat(botTester.rows("teacher")).isEmpty();
    }

    @Test
    void repeatedRegistrationShouldKeepOriginalTeacherAndAccount() {
        register();
        var teachers = botTester.rows("teacher");
        assertThat(teachers).hasSize(1);
        botTester.reset();

        botTester.command("/register");

        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(botTester.messages()).extracting(BotCall.SentMessage::text).containsExactly(ALREADY_REGISTERED);
        botTester.command("/account");
        assertThat(botTester.chatState()).isEqualTo("ACCOUNT");
        assertThat(botTester.lastMessage().text()).contains("Имя: Иван");
        assertThat(botTester.rows("teacher")).isEqualTo(teachers);
    }

    private void register() {
        botTester.command("/register");
        botTester.text("Иван");
    }
}
