package com.hydroyura.eta.chatbot.view.lesson;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import java.util.List;
import org.junit.jupiter.api.Test;

import static com.hydroyura.eta.chatbot.view.Messages.CHOOSE_LESSON_TO_FINISH;
import static org.assertj.core.api.Assertions.assertThat;

class LessonViewTest {

    @Test
    void shouldRenderFinishChoiceWithRowPerActiveLesson() {
        var result = LessonView.finishChoice(List.of(
                new ActiveLessonEntry("lesson-1", "Анна"),
                new ActiveLessonEntry("lesson-2", "Борис")));

        assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithInlineKeyboard.class, inline -> {
            assertThat(inline.text()).isEqualTo(CHOOSE_LESSON_TO_FINISH);
            assertThat(inline.keyboard()).hasSize(2);
            assertThat(inline.keyboard().get(0)).extracting(ActionResult.InlineButton::text)
                    .containsExactly("🏁 Завершить · Анна");
            assertThat(inline.keyboard().get(0)).extracting(ActionResult.InlineButton::callbackData)
                    .containsExactly("lesson:finish:lesson-1");
            assertThat(inline.keyboard().get(1)).extracting(ActionResult.InlineButton::text)
                    .containsExactly("🏁 Завершить · Борис");
            assertThat(inline.keyboard().get(1)).extracting(ActionResult.InlineButton::callbackData)
                    .containsExactly("lesson:finish:lesson-2");
        });
    }

    @Test
    void shouldRenderFinishSummaryWithActionButtonsAndCleanup() {
        var result = LessonView.finishMenuWithKeyBoard("14.12.2026", 12, List.of("apple"), "Анна", 55);

        assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithInlineKeyboard.class, inline -> {
            assertThat(inline.text()).contains("🏁 Урок завершён!", "📅 Дата: 14.12.2026", "⏱ Длительность: 12 мин.",
                    "📝 Слова: apple", "👤 Ученик: Анна");
            assertThat(inline.keyboard()).hasSize(4);
            assertThat(inline.cleanupMessageId()).isEqualTo(55);
        });
    }

    @Test
    void shouldRenderFinishSummaryWithoutCleanupByDefault() {
        var result = LessonView.finishMenuWithKeyBoard("14.12.2026", 0, List.of(), "Анна");

        assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithInlineKeyboard.class, inline -> {
            assertThat(inline.text()).contains("📝 Слова: —");
            assertThat(inline.cleanupMessageId()).isNull();
        });
    }
}
