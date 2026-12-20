package com.hydroyura.eta.chatbot.view.account;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.view.Buttons;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AccountViewTest {

    @Test
    void profileShouldContainOnboardingHelpButton() {
        var result = AccountView.profile("Иван", 0);

        var keyboard = ((ActionResult.TextWithInlineKeyboard) result).keyboard();
        var buttons = keyboard.stream().flatMap(java.util.Collection::stream).toList();

        assertThat(buttons)
                .anyMatch(button -> button.text().equals(Buttons.HELP)
                        && button.callbackData().equals("account:onboarding"));
    }

    @Test
    void profileKeyboardShouldKeepButtonLabelsCallbacksAndOrder() {
        var result = AccountView.profile("Иван", 0);

        var keyboard = ((ActionResult.TextWithInlineKeyboard) result).keyboard();

        assertThat(keyboard)
                .containsExactly(
                        java.util.List.of(new ActionResult.InlineButton(Buttons.SUPPORT, "account:support")),
                        java.util.List.of(new ActionResult.InlineButton("💳 Подписки", "account:subs")),
                        java.util.List.of(new ActionResult.InlineButton(Buttons.HELP, "account:onboarding")),
                        java.util.List.of(new ActionResult.InlineButton("🔙 Назад", "account:back")));
    }
}
