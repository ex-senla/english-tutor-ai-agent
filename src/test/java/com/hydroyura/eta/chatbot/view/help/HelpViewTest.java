package com.hydroyura.eta.chatbot.view.help;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Messages;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit-тесты экрана справки {@code ACTIVE} (issue #113, design D8, F8): текст ровно
 * {@link Messages#ONBOARDING_REVIEW} без суффикса «Главное меню», кнопки {@code videos:menu} и
 * возврата в главное меню {@code mainmenu:main}.
 */
class HelpViewTest {

    private static final List<List<ActionResult.InlineButton>> EXPECTED_KEYBOARD = List.of(
            List.of(new ActionResult.InlineButton(Buttons.LEARNING_VIDEOS, "videos:menu")),
            List.of(new ActionResult.InlineButton("🔙 Назад", "mainmenu:main")));

    @Test
    void referenceShouldSendNewMessageWithOnboardingTextAndTwoButtons() {
        var result = HelpView.reference();

        assertThat(result).isEqualTo(new ActionResult.TextWithInlineKeyboard(Messages.ONBOARDING_REVIEW,
                EXPECTED_KEYBOARD));
    }

    @Test
    void referenceShouldHaveExactOnboardingTextWithoutMainMenuSuffix() {
        var result = (ActionResult.TextWithInlineKeyboard) HelpView.reference();

        assertThat(result.text()).isEqualTo(Messages.ONBOARDING_REVIEW);
        assertThat(result.text()).doesNotContain("Главное меню");
        assertThat(result.cleanupMessageId()).isNull();
    }

    @Test
    void referenceShouldEditMessageOnReturnFromVideosMenu() {
        var result = HelpView.reference(42);

        assertThat(result).isEqualTo(new ActionResult.EditMessageText(42, Messages.ONBOARDING_REVIEW,
                EXPECTED_KEYBOARD));
    }

    @Test
    void editAndNewScreenShouldShareTextAndKeyboard() {
        var fresh = (ActionResult.TextWithInlineKeyboard) HelpView.reference();
        var edit = (ActionResult.EditMessageText) HelpView.reference(7);

        assertThat(edit.text()).isEqualTo(fresh.text());
        assertThat(edit.keyboard()).isEqualTo(fresh.keyboard());
    }
}
