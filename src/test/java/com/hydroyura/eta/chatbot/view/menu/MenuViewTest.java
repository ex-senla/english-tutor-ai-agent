package com.hydroyura.eta.chatbot.view.menu;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.view.lesson.ActiveLessonEntry;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static com.hydroyura.eta.chatbot.view.Messages.ACTIVE_LESSON_LINE;
import static com.hydroyura.eta.chatbot.view.Messages.ACTIVE_LESSONS_MORE;
import static org.assertj.core.api.Assertions.assertThat;

class MenuViewTest {

    @Test
    void shouldRenderPlainTextMenuWhenNoActiveLessons() {
        var result = MenuView.activeMenu(null, 42, List.of());

        assertThat(result).isInstanceOfSatisfying(ActionResult.TextResponse.class, response -> {
            assertThat(response.text()).isEqualTo("Главное меню");
            assertThat(response.cleanupMessageId()).isEqualTo(42);
        });
    }

    @Test
    void shouldRenderPlainTextMenuWhenActiveLessonsNull() {
        var result = MenuView.activeMenu(null, null, null);

        assertThat(result).isInstanceOf(ActionResult.TextResponse.class);
    }

    @Test
    void shouldRenderInlineBlockForSingleActiveLesson() {
        var result = MenuView.activeMenu(null, 7, List.of(new ActiveLessonEntry("lesson-1", "Анна")));

        assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithInlineKeyboard.class, inline -> {
            assertThat(inline.text()).contains("Главное меню");
            assertThat(inline.text()).contains(ACTIVE_LESSON_LINE.formatted("Анна"));
            assertThat(inline.cleanupMessageId()).isEqualTo(7);
            assertThat(inline.keyboard()).hasSize(1);
            assertThat(inline.keyboard().get(0)).extracting(ActionResult.InlineButton::text)
                    .containsExactly("▶ Продолжить · Анна", "🏁 Завершить · Анна");
            assertThat(inline.keyboard().get(0)).extracting(ActionResult.InlineButton::callbackData)
                    .containsExactly("lesson:resume:lesson-1", "lesson:finish:lesson-1");
        });
    }

    @Test
    void shouldRenderRowsForEachActiveLessonInGivenOrder() {
        var result = MenuView.activeMenu(null, null,
                List.of(new ActiveLessonEntry("lesson-1", "Анна"), new ActiveLessonEntry("lesson-2", "Борис")));

        assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithInlineKeyboard.class, inline -> {
            assertThat(inline.text()).contains("▶️ Идёт урок: Анна", "▶️ Идёт урок: Борис");
            assertThat(inline.keyboard()).hasSize(2);
            assertThat(inline.keyboard().get(0)).extracting(ActionResult.InlineButton::callbackData)
                    .containsExactly("lesson:resume:lesson-1", "lesson:finish:lesson-1");
            assertThat(inline.keyboard().get(1)).extracting(ActionResult.InlineButton::callbackData)
                    .containsExactly("lesson:resume:lesson-2", "lesson:finish:lesson-2");
        });
    }

    @Test
    void shouldLimitBlockToTenLessonsAndShowMoreCounter() {
        var lessons = new ArrayList<ActiveLessonEntry>();
        for (var i = 0; i < 11; i++) {
            lessons.add(new ActiveLessonEntry("lesson-" + i, "Ученик" + i));
        }

        var result = MenuView.activeMenu(null, null, lessons);

        assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithInlineKeyboard.class, inline -> {
            assertThat(inline.keyboard()).hasSize(10);
            assertThat(inline.text()).contains(ACTIVE_LESSONS_MORE.formatted(1));
            assertThat(inline.text()).doesNotContain("Ученик10");
        });
    }

    @Test
    void shouldNeverRenderImpersonationIndicator() {
        var variants = List.of(
                MenuView.activeMenu(),
                MenuView.activeMenu(7),
                MenuView.activeMenu(null, 7),
                MenuView.activeMenu(null, 7, List.of(new ActiveLessonEntry("lesson-1", "Анна"))),
                MenuView.activeMenuWithMessage("✅ Ученик 'Анна' добавлен!"),
                MenuView.activeMenuWithMessage("✅ Ученик 'Анна' добавлен!", null));

        for (var result : variants) {
            assertThat(textOf(result)).doesNotContain("Работа от имени", "от имени", "👤");
        }
    }

    @Test
    void shouldTruncateLongButtonLabelsAndKeepCallbackWithinLimit() {
        var longName = "ОченьДлинноеИмяУченикаКотороеНеПомещаетсяВПодписьКнопкиТелеграм";
        var result = MenuView.activeMenu(null, null,
                List.of(new ActiveLessonEntry("123e4567-e89b-12d3-a456-426614174000", longName)));

        assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithInlineKeyboard.class, inline -> {
            for (var button : inline.keyboard().get(0)) {
                assertThat(button.text().getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(64);
                assertThat(button.text()).endsWith("…");
                assertThat(button.callbackData().getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(64);
            }
        });
    }

    @Test
    void shouldRenderActiveMenuWithMessageAndBlock() {
        var result = MenuView.activeMenuWithMessage("✅ Ученик 'Анна' добавлен!", null,
                List.of(new ActiveLessonEntry("lesson-1", "Анна")));

        assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithInlineKeyboard.class, inline -> {
            assertThat(inline.text()).startsWith("✅ Ученик 'Анна' добавлен!").contains("Главное меню")
                    .contains("▶️ Идёт урок: Анна");
        });
    }

    @Test
    void shouldKeepCallbackPayloadsWithinTelegramLimitForFullUuid() {
        var result = MenuView.activeMenu(null, null,
                List.of(new ActiveLessonEntry("123e4567-e89b-12d3-a456-426614174000", "Анна")));

        assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithInlineKeyboard.class, inline -> {
            for (var button : inline.keyboard().get(0)) {
                assertThat(button.callbackData().getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(64);
            }
        });
    }

    private static String textOf(ActionResult result) {
        return switch (result) {
            case ActionResult.TextResponse(var text, var cleanup) -> text;
            case ActionResult.TextWithInlineKeyboard(var text, var keyboard, var cleanup) -> text;
            case ActionResult.TextWithReplyKeyboard(var text, var keyboard, var cleanup) -> text;
            default -> "";
        };
    }
}
