package com.hydroyura.eta.chatbot.view.menu;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.chatbot.view.lesson.ActiveLessonEntry;
import com.hydroyura.eta.chatbot.view.util.ViewUtils;
import com.hydroyura.eta.shared.api.Glyphs;
import com.hydroyura.eta.teacher.api.teacher.TeacherInfo;

import java.util.ArrayList;
import java.util.List;

import static com.hydroyura.eta.chatbot.view.Messages.ACTIVE_LESSONS_MORE;
import static com.hydroyura.eta.chatbot.view.Messages.ACTIVE_LESSON_LINE;
import static com.hydroyura.eta.chatbot.view.util.ViewUtils.createCallbackData;

public final class MenuView {

    /**
     * Максимум строк/пар кнопок активных уроков в главном меню (design D5).
     */
    static final int MAX_ACTIVE_LESSONS = 10;

    /** Заголовок главного меню (класс A, единый для экранов и тестов, design D3/F9). */
    public static final String MENU_TITLE = Glyphs.MAIN_MENU + " Главное меню:";

    private MenuView() {
    }

    public static ActionResult activeMenu() {
        return activeMenu(null, null, List.of());
    }

    public static ActionResult activeMenu(Integer cleanupMessageId) {
        return activeMenu(null, cleanupMessageId, List.of());
    }

    public static ActionResult activeMenu(TeacherInfo teacherInfo, Integer cleanupMessageId) {
        return activeMenu(teacherInfo, cleanupMessageId, List.of());
    }

    public static ActionResult activeMenu(TeacherInfo teacherInfo, Integer cleanupMessageId,
            List<ActiveLessonEntry> activeLessons) {
        return render(MENU_TITLE, cleanupMessageId, activeLessons);
    }

    public static ActionResult activeMenuWithMessage(String message) {
        return activeMenuWithMessage(message, null, List.of());
    }

    public static ActionResult activeMenuWithMessage(String message, TeacherInfo teacherInfo) {
        return activeMenuWithMessage(message, teacherInfo, List.of());
    }

    public static ActionResult activeMenuWithMessage(String message, TeacherInfo teacherInfo,
            List<ActiveLessonEntry> activeLessons) {
        return activeMenuWithMessage(message, teacherInfo, activeLessons, List.of());
    }

    /**
     * Главное меню с дополнительными рядами inline-кнопок в конце клавиатуры (issue #113, design D8):
     * так онбординг-сообщение после регистрации получает ряд «🎬 Обучающие ролики» только у себя,
     * не меняя структуру самого главного меню.
     */
    public static ActionResult activeMenuWithMessage(String message, TeacherInfo teacherInfo,
            List<ActiveLessonEntry> activeLessons, List<List<ActionResult.InlineButton>> extraRows) {
        var text = MENU_TITLE;
        if (message != null && !message.isBlank()) {
            text = message + "\n\n" + text;
        }
        return render(text, null, activeLessons, extraRows);
    }

    private static ActionResult render(String text, Integer cleanupMessageId, List<ActiveLessonEntry> activeLessons) {
        return render(text, cleanupMessageId, activeLessons, List.of());
    }

    private static ActionResult render(String text, Integer cleanupMessageId, List<ActiveLessonEntry> activeLessons,
            List<List<ActionResult.InlineButton>> extraRows) {
        var menuText = new StringBuilder(text);
        var keyboard = new ArrayList<List<ActionResult.InlineButton>>();

        if (activeLessons != null && !activeLessons.isEmpty()) {
            var shown = activeLessons.stream()
                    .limit(MAX_ACTIVE_LESSONS)
                    .toList();

            menuText.append("\n\n");
            for (var i = 0; i < shown.size(); i++) {
                if (i > 0) {
                    menuText.append('\n');
                }
                menuText.append(ACTIVE_LESSON_LINE.formatted(shown.get(i).studentName()));
            }
            if (activeLessons.size() > shown.size()) {
                menuText.append('\n').append(ACTIVE_LESSONS_MORE.formatted(activeLessons.size() - shown.size()));
            }

            shown.stream()
                    .map(MenuView::activeLessonRow)
                    .forEach(keyboard::add);
        }

        keyboard.addAll(quickNavigationRows());
        if (extraRows != null) {
            keyboard.addAll(extraRows);
        }
        return new ActionResult.TextWithInlineKeyboard(menuText.toString(), List.copyOf(keyboard), cleanupMessageId);
    }

    private static List<List<ActionResult.InlineButton>> quickNavigationRows() {
        return List.of(
                List.of(quickButton(Buttons.LIST_STUDENT, Callbacks.MAIN_MENU_LIST),
                        quickButton(Buttons.NEW_STUDENT, Callbacks.MAIN_MENU_NEW)),
                List.of(quickButton(Buttons.FIND_STUDENT, Callbacks.MAIN_MENU_FIND),
                        quickButton(Buttons.ACCOUNT, Callbacks.MAIN_MENU_ACCOUNT)));
    }

    private static ActionResult.InlineButton quickButton(String label, String action) {
        return new ActionResult.InlineButton(label, createCallbackData(Callbacks.MAIN_MENU, action));
    }

    private static List<ActionResult.InlineButton> activeLessonRow(ActiveLessonEntry lesson) {
        var resume = new ActionResult.InlineButton(
                ViewUtils.truncateButtonLabel(Buttons.RESUME_LESSON_FOR.formatted(lesson.studentName())),
                createCallbackData(Callbacks.LESSON, Callbacks.RESUME, lesson.lessonId()));
        var finish = new ActionResult.InlineButton(
                ViewUtils.truncateButtonLabel(Buttons.FINISH_LESSON_FOR.formatted(lesson.studentName())),
                createCallbackData(Callbacks.LESSON, Callbacks.FINISH, lesson.lessonId()));
        return List.of(resume, finish);
    }
}
