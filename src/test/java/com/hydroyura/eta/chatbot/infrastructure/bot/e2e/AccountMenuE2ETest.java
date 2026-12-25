package com.hydroyura.eta.chatbot.infrastructure.bot.e2e;

import com.hydroyura.eta.chatbot.view.Buttons;
import java.util.List;
import org.junit.jupiter.api.Test;

import static com.hydroyura.eta.chatbot.view.Messages.ONBOARDING_REVIEW;
import static com.hydroyura.eta.chatbot.view.Messages.SUBSCRIPTIONS_STUB;
import static com.hydroyura.eta.chatbot.view.Messages.SUPPORT_SENT;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * E2E личного кабинета: заглушка подписок и поддержка из ЛК, трассируемые на
 * {@code e2e-bot-testing / E2E-сценарий личного кабинета: подписки и поддержка}.
 */
class AccountMenuE2ETest extends BotE2eTestBase {

    @Test
    void shouldOpenAccountByCommand() {
        register();

        botTester.command("/account");

        assertThat(botTester.chatState()).isEqualTo("ACCOUNT");
        assertThat(botTester.lastMessage().text()).contains("Иван").contains("0");
    }

    @Test
    void shouldDeleteAccountInlineMessageOnBack() {
        register();
        botTester.command("/account");
        int accountMessageId = botTester.lastMessageId();

        botTester.callback(accountMessageId, "account:back");

        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(botTester.deletes()).anyMatch(delete -> delete.messageId() == accountMessageId);
        var menu = botTester.lastMessage();
        assertThat(menu.keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(menu.text()).contains("Главное меню");
        assertThat(botTester.liveInlineMenuId()).isEqualTo(menu.messageId());
    }

    @Test
    void shouldShowSubscriptionsStubWithBackButtonByEditingAccountMessage() {
        register();

        botTester.button(Buttons.ACCOUNT);
        assertThat(botTester.chatState()).isEqualTo("ACCOUNT");
        int accountId = botTester.lastMessageId();

        botTester.reset();
        botTester.callback(accountId, "account:subs");

        assertThat(botTester.chatState()).isEqualTo("ACCOUNT");
        assertThat(botTester.messages()).isEmpty();
        assertThat(botTester.deletes()).isEmpty();
        assertSingleEditWithBackToProfile(accountId, SUBSCRIPTIONS_STUB);
        assertThat(botTester.liveInlineMenuId()).isEqualTo(accountId);
    }

    @Test
    void shouldReturnToProfileFromSubscriptionsByBackButton() {
        register();
        botTester.button(Buttons.ACCOUNT);
        int accountId = botTester.lastMessageId();
        botTester.callback(accountId, "account:subs");

        botTester.reset();
        botTester.callback(accountId, "account:profile");

        assertProfileRestored(accountId);
    }

    @Test
    void shouldReturnToProfileFromOnboardingReviewByBackButton() {
        register();
        botTester.button(Buttons.ACCOUNT);
        int accountId = botTester.lastMessageId();

        botTester.reset();
        botTester.callback(accountId, "account:onboarding");

        assertThat(botTester.chatState()).isEqualTo("ACCOUNT");
        assertThat(botTester.messages()).isEmpty();
        assertReviewEditedWithVideosAndBackButtons(accountId);
        assertThat(botTester.liveInlineMenuId()).isEqualTo(accountId);
        assertThat(botTester.rows("teacher").get(0).get("onboarding_completed")).isEqualTo(true);

        botTester.reset();
        botTester.callback(accountId, "account:profile");

        assertProfileRestored(accountId);
        assertThat(botTester.rows("teacher").get(0).get("onboarding_completed")).isEqualTo(true);
    }

    @Test
    void shouldReturnToMainMenuAfterNavigatingThroughSubScreensAndBack() {
        register();
        botTester.button(Buttons.ACCOUNT);
        int accountId = botTester.lastMessageId();
        botTester.callback(accountId, "account:subs");
        botTester.callback(accountId, "account:profile");
        botTester.callback(accountId, "account:onboarding");
        botTester.callback(accountId, "account:profile");
        assertThat(botTester.chatState()).isEqualTo("ACCOUNT");

        botTester.reset();
        botTester.callback(accountId, "account:back");

        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(botTester.deletes()).anyMatch(delete -> delete.messageId() == accountId);
        var menu = botTester.lastMessage();
        assertThat(menu.text()).contains("Главное меню");
        assertThat(botTester.liveInlineMenuId()).isEqualTo(menu.messageId());
    }

    private void assertReviewEditedWithVideosAndBackButtons(int accountId) {
        assertThat(botTester.edits()).hasSize(1);
        var edit = botTester.edits().get(0);
        assertThat(edit.messageId()).isEqualTo(accountId);
        assertThat(edit.text()).isEqualTo(ONBOARDING_REVIEW);
        assertThat(edit.buttons()).hasSize(2);
        assertThat(edit.buttons().get(0)).extracting(BotButton::label, BotButton::callbackData)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(Buttons.LEARNING_VIDEOS, "videos:menu"));
        assertThat(edit.buttons().get(1)).extracting(BotButton::label, BotButton::callbackData)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("🔙 Назад", "account:profile"));
    }

    private void assertSingleEditWithBackToProfile(int accountId, String expectedText) {
        assertThat(botTester.edits()).hasSize(1);
        var edit = botTester.edits().get(0);
        assertThat(edit.messageId()).isEqualTo(accountId);
        assertThat(edit.text()).isEqualTo(expectedText);
        assertThat(edit.buttons()).hasSize(1);
        assertThat(edit.buttons().get(0)).hasSize(1);
        assertThat(edit.buttons().get(0).get(0).label()).isEqualTo("🔙 Назад");
        assertThat(edit.buttons().get(0).get(0).callbackData()).isEqualTo("account:profile");
    }

    private void assertProfileRestored(int accountId) {
        assertThat(botTester.chatState()).isEqualTo("ACCOUNT");
        assertThat(botTester.messages()).isEmpty();
        assertThat(botTester.deletes()).isEmpty();
        assertThat(botTester.edits()).hasSize(1);
        var edit = botTester.edits().get(0);
        assertThat(edit.messageId()).isEqualTo(accountId);
        assertThat(edit.text()).contains("Иван").contains("Учеников: 0");
        assertThat(edit.buttons().stream().flatMap(List::stream).map(BotButton::callbackData))
                .containsExactly("account:support", "account:subs", "account:onboarding", "account:back");
        assertThat(botTester.liveInlineMenuId()).isEqualTo(accountId);
    }

    @Test
    void shouldOpenSupportFromAccount() {
        register();

        botTester.button(Buttons.ACCOUNT);
        assertThat(botTester.chatState()).isEqualTo("ACCOUNT");

        botTester.callback("account:support");
        assertThat(botTester.chatState()).isEqualTo("SUPPORT");
        assertThat(botTester.count("support_thread")).isEqualTo(1);

        botTester.text("Помогите, пожалуйста");
        assertThat(botTester.count("support_message")).isEqualTo(1);
        assertThat(botTester.rows("support_message").get(0).get("author")).isEqualTo("TEACHER");
        assertThat(botTester.lastMessage().text()).contains(SUPPORT_SENT.trim());
    }

    private void register() {
        botTester.command("/register");
        botTester.text("Иван");
        botTester.reset();
    }
}
