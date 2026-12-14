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
import static com.hydroyura.eta.chatbot.view.Messages.IMPERSONATION_INDICATOR;
import static com.hydroyura.eta.chatbot.view.util.ViewUtils.createCallbackData;

public final class MenuView {

    /**
     * Максимум строк/пар кнопок активных уроков в главном меню (design D5).
     */
    static final int MAX_ACTIVE_LESSONS = 10;

    private MenuView() {
    }

    public static ActionResult activeMenu() {
        return activeMenu(null, null, null, List.of());
    }

    public static ActionResult activeMenu(Integer cleanupMessageId) {
        return activeMenu(null, null, cleanupMessageId, List.of());
    }

    public static ActionResult activeMenu(TeacherInfo teacherInfo, String actingTeacherName) {
        return activeMenu(teacherInfo, actingTeacherName, null, List.of());
    }

    public static ActionResult activeMenu(TeacherInfo teacherInfo, String actingTeacherName,
            Integer cleanupMessageId) {
        return activeMenu(teacherInfo, actingTeacherName, cleanupMessageId, List.of());
    }

    public static ActionResult activeMenu(TeacherInfo teacherInfo, String actingTeacherName,
            Integer cleanupMessageId, List<ActiveLessonEntry> activeLessons) {
        var text = activeMenuText(teacherInfo, actingTeacherName);
        return render(text, cleanupMessageId, activeLessons);
    }

    public static ActionResult activeMenuWithMessage(String message) {
        return activeMenuWithMessage(message, null, null, List.of());
    }

    public static ActionResult activeMenuWithMessage(String message, TeacherInfo teacherInfo,
            String actingTeacherName) {
        return activeMenuWithMessage(message, teacherInfo, actingTeacherName, List.of());
    }

    public static ActionResult activeMenuWithMessage(String message, TeacherInfo teacherInfo,
            String actingTeacherName, List<ActiveLessonEntry> activeLessons) {
        var text = activeMenuText(teacherInfo, actingTeacherName);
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

    private static String activeMenuText(TeacherInfo teacherInfo, String actingTeacherName) {
        var text = new StringBuilder("Главное меню");
        if (actingTeacherName != null && !actingTeacherName.isBlank()) {
            text.append("\n\n").append(IMPERSONATION_INDICATOR.formatted(actingTeacherName));
        }
        return text.toString();
    }
}
