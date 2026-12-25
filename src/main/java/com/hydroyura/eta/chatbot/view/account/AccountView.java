package com.hydroyura.eta.chatbot.view.account;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.chatbot.view.videos.VideoView;

import java.util.List;

import static com.hydroyura.eta.chatbot.view.util.ViewUtils.createCallbackData;

public final class AccountView {

    private AccountView() {
    }

    public static ActionResult profile(String name, int activeStudentCount) {
        return new ActionResult.TextWithInlineKeyboard(
                Messages.ACCOUNT_PROFILE.formatted(name, activeStudentCount),
                profileKeyboard());
    }

    public static ActionResult profile(int messageId, String name, int activeStudentCount) {
        return new ActionResult.EditMessageText(messageId,
                Messages.ACCOUNT_PROFILE.formatted(name, activeStudentCount),
                profileKeyboard());
    }

    public static ActionResult subscriptionsStub(int messageId) {
        return new ActionResult.EditMessageText(messageId, Messages.SUBSCRIPTIONS_STUB, backToProfileKeyboard());
    }

    public static ActionResult onboardingReview(int messageId) {
        return new ActionResult.EditMessageText(messageId, Messages.ONBOARDING_REVIEW, onboardingReviewKeyboard());
    }

    private static List<List<ActionResult.InlineButton>> onboardingReviewKeyboard() {
        return List.of(
                List.of(VideoView.entryButton()),
                List.of(button(Buttons.BACK, Callbacks.PROFILE)));
    }

    private static List<List<ActionResult.InlineButton>> backToProfileKeyboard() {
        return List.of(List.of(button(Buttons.BACK, Callbacks.PROFILE)));
    }

    private static List<List<ActionResult.InlineButton>> profileKeyboard() {
        return List.of(
                List.of(button(Buttons.SUPPORT, Callbacks.SUPPORT)),
                List.of(button(Buttons.SUBSCRIPTIONS, Callbacks.SUBSCRIPTIONS)),
                List.of(button(Buttons.HELP, Callbacks.ONBOARDING)),
                List.of(button(Buttons.BACK, Callbacks.BACK)));
    }

    private static ActionResult.InlineButton button(String label, String payload) {
        return new ActionResult.InlineButton(label, createCallbackData(Callbacks.ACCOUNT, payload));
    }
}
