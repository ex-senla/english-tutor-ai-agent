package com.hydroyura.eta.chatbot.view.videos;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.chatbot.view.Messages;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit-тесты экрана меню обучающих роликов (issue #113, design D8): три ряда по две темы в
 * порядке каталога и «🔙 Назад» ({@code videos:back}); кнопка входа едина для трёх точек входа.
 */
class VideoViewTest {

    private static final int MAX_CALLBACK_BYTES = 64;

    @Test
    void menuShouldEditMessageWithSixTopicsAndBackButton() {
        var result = VideoView.menu(42);

        assertThat(result).isInstanceOfSatisfying(ActionResult.EditMessageText.class, edit -> {
            assertThat(edit.messageId()).isEqualTo(42);
            assertThat(edit.text()).isEqualTo(Messages.VIDEOS_MENU);
            assertThat(edit.keyboard()).hasSize(4);
            assertThat(edit.keyboard().get(0)).extracting(ActionResult.InlineButton::callbackData)
                    .containsExactly("videos:registration", "videos:student");
            assertThat(edit.keyboard().get(1)).extracting(ActionResult.InlineButton::callbackData)
                    .containsExactly("videos:lesson", "videos:exercise");
            assertThat(edit.keyboard().get(2)).extracting(ActionResult.InlineButton::callbackData)
                    .containsExactly("videos:account", "videos:support");
            assertThat(edit.keyboard().get(3)).containsExactly(
                    new ActionResult.InlineButton(Buttons.NAV_BACK, "videos:back"));
        });
    }

    @Test
    void menuTopicLabelsShouldFollowCatalogOrder() {
        var edit = (ActionResult.EditMessageText) VideoView.menu(1);
        var labels = edit.keyboard().stream()
                .flatMap(List::stream)
                .map(ActionResult.InlineButton::text)
                .toList();

        assertThat(labels).containsExactly(
                VideoTopic.REGISTRATION.buttonLabel(), VideoTopic.STUDENT.buttonLabel(),
                VideoTopic.LESSON.buttonLabel(), VideoTopic.EXERCISE.buttonLabel(),
                VideoTopic.ACCOUNT.buttonLabel(), VideoTopic.SUPPORT.buttonLabel(),
                Buttons.NAV_BACK);
    }

    @Test
    void everyMenuCallbackShouldFitTelegramLimit() {
        var edit = (ActionResult.EditMessageText) VideoView.menu(1);

        for (var button : edit.keyboard().stream().flatMap(List::stream).toList()) {
            assertThat(button.callbackData().getBytes(StandardCharsets.UTF_8).length)
                    .as("callback %s", button.callbackData()).isLessThanOrEqualTo(MAX_CALLBACK_BYTES);
            assertThat(button.callbackData()).startsWith("videos:");
            assertThat(button.text().getBytes(StandardCharsets.UTF_8).length)
                    .as("подпись %s", button.text()).isLessThanOrEqualTo(64);
        }
    }

    @Test
    void entryButtonShouldUseCatalogLabelAndMenuCallback() {
        var button = VideoView.entryButton();

        assertThat(button.text()).isEqualTo(Buttons.LEARNING_VIDEOS).isEqualTo("🎬 Обучающие ролики");
        assertThat(button.callbackData()).isEqualTo("videos:menu");
        assertThat(button.callbackData()).isEqualTo(Callbacks.VIDEOS + ":" + Callbacks.MENU);
        assertThat(button.text().getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(64);
        assertThat(button.callbackData().getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(64);
    }

    @Test
    void entryButtonLabelShouldNotBeReplyButton() {
        assertThat(Buttons.REPLY_BUTTONS).doesNotContain(Buttons.LEARNING_VIDEOS);
        assertThat(Buttons.REPLY_BUTTONS).doesNotContain(Buttons.NAV_BACK);
    }
}
