package com.hydroyura.eta.chatbot.view.account;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Messages;
import java.nio.charset.StandardCharsets;
import java.util.List;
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

    @Test
    void subscriptionsStubShouldEditMessageWithSingleBackToProfileButton() {
        var result = AccountView.subscriptionsStub(7);

        assertThat(result).isEqualTo(new ActionResult.EditMessageText(7, Messages.SUBSCRIPTIONS_STUB,
                List.of(List.of(new ActionResult.InlineButton("🔙 Назад", "account:profile")))));
    }

    @Test
    void onboardingReviewShouldEditMessageWithVideosEntryAndBackToProfileButtons() {
        var result = AccountView.onboardingReview(7);

        assertThat(result).isEqualTo(new ActionResult.EditMessageText(7, Messages.ONBOARDING_REVIEW,
                List.of(
                        List.of(new ActionResult.InlineButton(Buttons.LEARNING_VIDEOS, "videos:menu")),
                        List.of(new ActionResult.InlineButton("🔙 Назад", "account:profile")))));
    }

    @Test
    void profileEditShouldKeepTextAndKeyboardOfProfile() {
        var fresh = (ActionResult.TextWithInlineKeyboard) AccountView.profile("Иван", 3);

        var edit = (ActionResult.EditMessageText) AccountView.profile(7, "Иван", 3);

        assertThat(edit.messageId()).isEqualTo(7);
        assertThat(edit.text()).isEqualTo(Messages.ACCOUNT_PROFILE.formatted("Иван", 3));
        assertThat(edit.keyboard()).isEqualTo(fresh.keyboard());
    }

    @Test
    void profileCallbackShouldFitTelegramLimitAndBeUniqueAmongAccountPayloads() {
        var profile = (ActionResult.TextWithInlineKeyboard) AccountView.profile("Иван", 0);
        var payloads = profile.keyboard().stream().flatMap(java.util.Collection::stream)
                .map(ActionResult.InlineButton::callbackData).toList();

        assertThat("account:profile".getBytes(StandardCharsets.UTF_8)).hasSizeLessThanOrEqualTo(64);
        assertThat(payloads).doesNotContain("account:profile");
    }
}
