package com.hydroyura.eta.chatbot.view.menu;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.chatbot.view.lesson.ActiveLessonEntry;
import com.hydroyura.eta.chatbot.view.util.ViewUtils;
import com.hydroyura.eta.teacher.api.teacher.TeacherInfo;

import java.util.List;

import static com.hydroyura.eta.chatbot.view.Messages.ACTIVE_LESSONS_MORE;
import static com.hydroyura.eta.chatbot.view.Messages.ACTIVE_LESSON_LINE;
import static com.hydroyura.eta.chatbot.view.util.ViewUtils.createCallbackData;

public final class MenuView {

    /**
     * Максимум строк/пар кнопок активных уроков в главном меню (design D5).
     */
    static final int MAX_ACTIVE_LESSONS = 10;

    private static final String MENU_TITLE = "Главное меню";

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
        var text = MENU_TITLE;
        if (message != null && !message.isBlank()) {
            text = message + "\n\n" + text;
        }
        return render(text, null, activeLessons);
    }

    private static ActionResult render(String text, Integer cleanupMessageId, List<ActiveLessonEntry> activeLessons) {
        if (activeLessons == null || activeLessons.isEmpty()) {
            return new ActionResult.TextResponse(text, cleanupMessageId);
        }

        var shown = activeLessons.stream()
                .limit(MAX_ACTIVE_LESSONS)
                .toList();

        var menuText = new StringBuilder(text).append("\n\n");
        for (var i = 0; i < shown.size(); i++) {
            if (i > 0) {
                menuText.append('\n');
            }
            menuText.append(ACTIVE_LESSON_LINE.formatted(shown.get(i).studentName()));
        }
        if (activeLessons.size() > shown.size()) {
            menuText.append('\n').append(ACTIVE_LESSONS_MORE.formatted(activeLessons.size() - shown.size()));
        }

        var keyboard = shown.stream()
                .map(MenuView::activeLessonRow)
                .toList();
        return new ActionResult.TextWithInlineKeyboard(menuText.toString(), keyboard, cleanupMessageId);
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
