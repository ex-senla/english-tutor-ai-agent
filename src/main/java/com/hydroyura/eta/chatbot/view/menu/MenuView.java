package com.hydroyura.eta.chatbot.view.menu;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.teacher.api.teacher.TeacherInfo;

import static com.hydroyura.eta.chatbot.view.Messages.IMPERSONATION_INDICATOR;

public final class MenuView {

    private MenuView() {
    }

    public static ActionResult activeMenu() {
        return activeMenu(null, null, null);
    }

    public static ActionResult activeMenu(Integer cleanupMessageId) {
        return activeMenu(null, null, cleanupMessageId);
    }

    public static ActionResult activeMenu(TeacherInfo teacherInfo, String actingTeacherName) {
        return activeMenu(teacherInfo, actingTeacherName, null);
    }

    public static ActionResult activeMenuWithMessage(String message) {
        return activeMenuWithMessage(message, null, null);
    }

    public static ActionResult activeMenuWithMessage(String message, TeacherInfo teacherInfo,
            String actingTeacherName) {
        var text = activeMenuText(teacherInfo, actingTeacherName);
        if (message != null && !message.isBlank()) {
            text = message + "\n\n" + text;
        }
        return new ActionResult.TextResponse(text);
    }

    public static ActionResult activeMenu(TeacherInfo teacherInfo, String actingTeacherName,
            Integer cleanupMessageId) {
        return new ActionResult.TextResponse(activeMenuText(teacherInfo, actingTeacherName), cleanupMessageId);
    }

    private static String activeMenuText(TeacherInfo teacherInfo, String actingTeacherName) {
        var text = new StringBuilder("Главное меню");
        if (actingTeacherName != null && !actingTeacherName.isBlank()) {
            text.append("\n\n").append(IMPERSONATION_INDICATOR.formatted(actingTeacherName));
        }
        return text.toString();
    }
}
