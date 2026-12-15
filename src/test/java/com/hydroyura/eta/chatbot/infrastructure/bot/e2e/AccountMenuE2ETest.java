package com.hydroyura.eta.chatbot.infrastructure.bot.e2e;

import com.hydroyura.eta.chatbot.view.Buttons;
import org.junit.jupiter.api.Test;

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
    void shouldShowSubscriptionsStub() {
        register();

        botTester.button(Buttons.ACCOUNT);
        assertThat(botTester.chatState()).isEqualTo("ACCOUNT");

        botTester.callback("account:subs");
        assertThat(botTester.chatState()).isEqualTo("ACCOUNT");
        assertThat(botTester.lastMessage().text()).isEqualTo(SUBSCRIPTIONS_STUB);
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
