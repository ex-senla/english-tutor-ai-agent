package com.hydroyura.eta.chatbot.view.menu;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.action.CallbackData;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.chatbot.view.account.AccountView;
import com.hydroyura.eta.chatbot.view.lesson.ActiveLessonEntry;
import com.hydroyura.eta.chatbot.view.students.StudentView;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.api.student.StudentInfo;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import com.hydroyura.eta.teacher.api.teacher.TeacherInfo;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static com.hydroyura.eta.chatbot.view.Messages.ACTIVE_LESSONS_MORE;
import static com.hydroyura.eta.chatbot.view.Messages.ACTIVE_LESSON_LINE;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit-тесты рендера главного меню (issue #128): меню всегда {@code TextWithInlineKeyboard} с
 * двумя рядами быстрых кнопок; блок активных уроков располагается выше быстрых кнопок.
 */
class MenuViewTest {

    private static final String TITLE = MenuView.MENU_TITLE;

    private static final List<ActionResult.InlineButton> QUICK_ROW_1 = List.of(
            new ActionResult.InlineButton("👥 Мои студенты", "mainmenu:list"),
            new ActionResult.InlineButton("➕ Новый студент", "mainmenu:new"));

    private static final List<ActionResult.InlineButton> QUICK_ROW_2 = List.of(
            new ActionResult.InlineButton("🔍 Найти ученика", "mainmenu:find"),
            new ActionResult.InlineButton("👤 Личный кабинет", "mainmenu:account"));

    @Test
    void shouldRenderQuickButtonsWhenNoActiveLessons() {
        var result = MenuView.activeMenu(null, 42, List.of());

        var menu = inlineMenu(result);
        assertThat(menu.text()).isEqualTo(TITLE);
        assertThat(menu.cleanupMessageId()).isEqualTo(42);
        assertThat(menu.keyboard()).containsExactly(QUICK_ROW_1, QUICK_ROW_2);
        for (var button : flatten(menu)) {
            var data = CallbackData.parse(button.callbackData());
            assertThat(data.prefix()).isEqualTo("mainmenu");
            assertThat(data.payload()).isIn("list", "new", "find", "account");
        }
    }

    @Test
    void shouldRenderQuickButtonsWhenActiveLessonsNullOrEmpty() {
        var nullLessons = MenuView.activeMenu(null, null, null);
        var emptyLessons = MenuView.activeMenu(null, 7, List.of());

        var nullMenu = inlineMenu(nullLessons);
        assertThat(nullMenu.text()).isEqualTo(TITLE);
        assertThat(nullMenu.cleanupMessageId()).isNull();
        assertThat(nullMenu.keyboard()).containsExactly(QUICK_ROW_1, QUICK_ROW_2);

        var emptyMenu = inlineMenu(emptyLessons);
        assertThat(emptyMenu.text()).isEqualTo(TITLE);
        assertThat(emptyMenu.cleanupMessageId()).isEqualTo(7);
        assertThat(emptyMenu.keyboard()).containsExactly(QUICK_ROW_1, QUICK_ROW_2);
    }

    @Test
    void shouldContainOnlyFourQuickButtonsOnEveryFactory() {
        var teacher = new TeacherInfo(TeacherId.generate(), "Учитель", true);
        var variants = List.of(
                MenuView.activeMenu(),
                MenuView.activeMenu(1),
                MenuView.activeMenu(teacher, 1),
                MenuView.activeMenu(teacher, 1, List.of()),
                MenuView.activeMenuWithMessage("Готово"),
                MenuView.activeMenuWithMessage("Готово", teacher),
                MenuView.activeMenuWithMessage("Готово", teacher, List.of()));

        for (var result : variants) {
            var menu = inlineMenu(result);
            assertQuickRowsAtEnd(menu);
            assertThat(menu.keyboard()).hasSize(2);
            assertThat(labels(menu)).containsExactly("👥 Мои студенты", "➕ Новый студент", "🔍 Найти ученика",
                    "👤 Личный кабинет");
            assertThat(labels(menu)).noneMatch(label -> label.contains("Поддержка") || label.contains("Админка")
                    || label.contains("Упражнения") || label.contains("Справка") || label.contains("Назад"));
        }
    }

    @Test
    void shouldKeepAllButtonsWithinTelegramLimits() {
        var menus = List.of(
                inlineMenu(MenuView.activeMenu(null, null, List.of())),
                inlineMenu(MenuView.activeMenu(null, null, List.of(new ActiveLessonEntry("lesson-1", "Анна")))),
                inlineMenu(menuWithLessons(11)));

        for (var menu : menus) {
            for (var button : flatten(menu)) {
                assertThat(button.text().getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(64);
                assertThat(button.callbackData().getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(64);
                assertThat(CallbackData.parse(button.callbackData()).raw()).isEqualTo(button.callbackData());
            }
            for (var quickRow : List.of(QUICK_ROW_1, QUICK_ROW_2)) {
                for (var quick : quickRow) {
                    var actual = flatten(menu).stream()
                            .filter(button -> button.callbackData().equals(quick.callbackData()))
                            .toList();
                    assertThat(actual).as("быстрая кнопка %s", quick.callbackData()).containsExactly(quick);
                    assertThat(actual.get(0).text()).doesNotEndWith("…");
                }
            }
        }
    }

    @Test
    void shouldRenderActiveLessonBlockAboveQuickButtons() {
        var result = MenuView.activeMenu(null, 7, List.of(new ActiveLessonEntry("lesson-1", "Анна")));

        var menu = inlineMenu(result);
        assertThat(menu.text()).isEqualTo(TITLE + "\n\n" + ACTIVE_LESSON_LINE.formatted("Анна"));
        assertThat(menu.cleanupMessageId()).isEqualTo(7);
        assertThat(menu.keyboard()).hasSize(3);
        assertThat(menu.keyboard().get(0)).containsExactly(
                new ActionResult.InlineButton("▶ Продолжить · Анна", "lesson:resume:lesson-1"),
                new ActionResult.InlineButton("🏁 Завершить · Анна", "lesson:finish:lesson-1"));
        assertThat(menu.keyboard().get(1)).isEqualTo(QUICK_ROW_1);
        assertThat(menu.keyboard().get(2)).isEqualTo(QUICK_ROW_2);
    }

    @Test
    void shouldRenderRowsForEachActiveLessonInGivenOrder() {
        var result = MenuView.activeMenu(null, null,
                List.of(new ActiveLessonEntry("lesson-1", "Анна"), new ActiveLessonEntry("lesson-2", "Борис")));

        var menu = inlineMenu(result);
        assertThat(menu.text()).contains("▶ Идёт урок: Анна", "▶ Идёт урок: Борис");
        assertThat(menu.text().indexOf("Анна")).isLessThan(menu.text().indexOf("Борис"));
        assertThat(menu.keyboard()).hasSize(4);
        assertThat(menu.keyboard().get(0)).extracting(ActionResult.InlineButton::callbackData)
                .containsExactly("lesson:resume:lesson-1", "lesson:finish:lesson-1");
        assertThat(menu.keyboard().get(1)).extracting(ActionResult.InlineButton::callbackData)
                .containsExactly("lesson:resume:lesson-2", "lesson:finish:lesson-2");
        assertThat(menu.keyboard().get(2)).isEqualTo(QUICK_ROW_1);
        assertThat(menu.keyboard().get(3)).isEqualTo(QUICK_ROW_2);
    }

    @Test
    void shouldLimitBlockToTenLessonsAndShowMoreCounter() {
        var result = menuWithLessons(11);

        var menu = inlineMenu(result);
        assertThat(menu.keyboard()).hasSize(12);
        assertThat(flatten(menu)).hasSize(24);
        for (var i = 0; i < 10; i++) {
            assertThat(menu.keyboard().get(i)).extracting(ActionResult.InlineButton::callbackData)
                    .containsExactly("lesson:resume:lesson-" + i, "lesson:finish:lesson-" + i);
        }
        assertThat(menu.keyboard().get(10)).isEqualTo(QUICK_ROW_1);
        assertThat(menu.keyboard().get(11)).isEqualTo(QUICK_ROW_2);
        assertThat(menu.text()).contains(ACTIVE_LESSONS_MORE.formatted(1));
        assertThat(menu.text()).doesNotContain("Ученик10");
    }

    @Test
    void shouldRenderMessageAndQuickButtonsWithoutActiveLessons() {
        var result = MenuView.activeMenuWithMessage("✅ Ученик 'Аня' добавлен");

        var menu = inlineMenu(result);
        assertThat(menu.text()).isEqualTo("✅ Ученик 'Аня' добавлен\n\n" + TITLE);
        assertThat(menu.cleanupMessageId()).isNull();
        assertThat(menu.keyboard()).containsExactly(QUICK_ROW_1, QUICK_ROW_2);
    }

    @Test
    void shouldRenderMessageAndQuickButtonsWithActiveLesson() {
        var result = MenuView.activeMenuWithMessage("✅ Ученик 'Аня' добавлен", null,
                List.of(new ActiveLessonEntry("lesson-1", "Анна")));

        var menu = inlineMenu(result);
        assertThat(menu.text()).startsWith("✅ Ученик 'Аня' добавлен").contains(TITLE)
                .contains("▶ Идёт урок: Анна");
        assertThat(menu.cleanupMessageId()).isNull();
        assertThat(menu.keyboard()).hasSize(3);
        assertThat(menu.keyboard().get(1)).isEqualTo(QUICK_ROW_1);
        assertThat(menu.keyboard().get(2)).isEqualTo(QUICK_ROW_2);
    }

    @Test
    void shouldAppendExtraRowsAfterQuickButtonsAndActiveLessons() {
        var extraRows = List.of(List.of(new ActionResult.InlineButton(Buttons.LEARNING_VIDEOS, "videos:menu")));

        var result = MenuView.activeMenuWithMessage(Messages.ONBOARDING_REVIEW, null,
                List.of(new ActiveLessonEntry("lesson-1", "Анна")), extraRows);

        var menu = inlineMenu(result);
        assertThat(menu.text()).isEqualTo(Messages.ONBOARDING_REVIEW + "\n\n" + TITLE + "\n\n"
                + ACTIVE_LESSON_LINE.formatted("Анна"));
        assertThat(menu.cleanupMessageId()).isNull();
        assertThat(menu.keyboard()).hasSize(4);
        assertThat(menu.keyboard().get(0)).extracting(ActionResult.InlineButton::callbackData)
                .containsExactly("lesson:resume:lesson-1", "lesson:finish:lesson-1");
        assertThat(menu.keyboard().get(1)).isEqualTo(QUICK_ROW_1);
        assertThat(menu.keyboard().get(2)).isEqualTo(QUICK_ROW_2);
        assertThat(menu.keyboard().get(3)).isEqualTo(extraRows.get(0));
    }

    @Test
    void shouldKeepOnboardingTextAndQuickButtons() {
        var variants = List.of(
                MenuView.activeMenuWithMessage(Messages.ONBOARDING_REVIEW),
                MenuView.activeMenuWithMessage(Messages.ONBOARDING_REVIEW, null, List.of()));

        for (var result : variants) {
            var menu = inlineMenu(result);
            assertThat(menu.text()).isEqualTo(Messages.ONBOARDING_REVIEW + "\n\n" + TITLE);
            assertThat(menu.cleanupMessageId()).isNull();
            assertThat(menu.keyboard()).containsExactly(QUICK_ROW_1, QUICK_ROW_2);
        }
    }

    @Test
    void shouldNeverRenderImpersonationIndicator() {
        var variants = List.of(
                MenuView.activeMenu(),
                MenuView.activeMenu(7),
                MenuView.activeMenu(null, 7),
                MenuView.activeMenu(null, 7, List.of(new ActiveLessonEntry("lesson-1", "Анна"))),
                MenuView.activeMenuWithMessage("✅ Ученик 'Анна' добавлен"),
                MenuView.activeMenuWithMessage("✅ Ученик 'Анна' добавлен", null));

        for (var result : variants) {
            assertThat(textOf(result)).doesNotContain("Работа от имени", "от имени", "👤");
        }
    }

    @Test
    void shouldNotAddQuickButtonsToOtherScreens() {
        var student = new StudentInfo(StudentId.generate(), "Анна");
        var screens = List.of(
                StudentView.studentsListMenu(List.of(student)),
                StudentView.searchPrompt(),
                StudentView.searchResults(List.of(student), 10),
                StudentView.searchNothingFound(),
                StudentView.optionsFresh("Анна", false, 0),
                AccountView.profile("Иван", 0));

        for (var screen : screens) {
            assertThat(callbacksOf(screen)).noneMatch(data -> data.startsWith("mainmenu"));
        }
        var prompt = inlineMenu(StudentView.searchPrompt());
        assertThat(prompt.keyboard()).containsExactly(List.of(new ActionResult.InlineButton(Buttons.BACK,
                "back:main")));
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
        var result = MenuView.activeMenuWithMessage("✅ Ученик 'Анна' добавлен", null,
                List.of(new ActiveLessonEntry("lesson-1", "Анна")));

        var menu = inlineMenu(result);
        assertThat(menu.text()).startsWith("✅ Ученик 'Анна' добавлен").contains(TITLE)
                .contains("▶ Идёт урок: Анна");
        assertQuickRowsAtEnd(menu);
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

    private static ActionResult menuWithLessons(int count) {
        var lessons = new ArrayList<ActiveLessonEntry>();
        for (var i = 0; i < count; i++) {
            lessons.add(new ActiveLessonEntry("lesson-" + i, "Ученик" + i));
        }
        return MenuView.activeMenu(null, null, lessons);
    }

    private static ActionResult.TextWithInlineKeyboard inlineMenu(ActionResult result) {
        assertThat(result).isInstanceOf(ActionResult.TextWithInlineKeyboard.class);
        return (ActionResult.TextWithInlineKeyboard) result;
    }

    private static void assertQuickRowsAtEnd(ActionResult.TextWithInlineKeyboard menu) {
        var rows = menu.keyboard();
        assertThat(rows).hasSizeGreaterThanOrEqualTo(2);
        assertThat(rows.subList(rows.size() - 2, rows.size())).containsExactly(QUICK_ROW_1, QUICK_ROW_2);
    }

    private static List<ActionResult.InlineButton> flatten(ActionResult.TextWithInlineKeyboard menu) {
        return menu.keyboard().stream().flatMap(List::stream).toList();
    }

    private static List<String> labels(ActionResult.TextWithInlineKeyboard menu) {
        return flatten(menu).stream().map(ActionResult.InlineButton::text).toList();
    }

    private static List<String> callbacksOf(ActionResult result) {
        return switch (result) {
            case ActionResult.TextWithInlineKeyboard(var text, var keyboard, var cleanup) -> keyboard.stream()
                    .flatMap(List::stream)
                    .map(ActionResult.InlineButton::callbackData)
                    .toList();
            case ActionResult.EditMessageText(var messageId, var text, var keyboard) -> keyboard.stream()
                    .flatMap(List::stream)
                    .map(ActionResult.InlineButton::callbackData)
                    .toList();
            case ActionResult.SendDocuments(var documents, var text, var keyboard) -> keyboard.stream()
                    .flatMap(List::stream)
                    .map(ActionResult.InlineButton::callbackData)
                    .toList();
            default -> List.of();
        };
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
