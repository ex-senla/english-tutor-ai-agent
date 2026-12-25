package com.hydroyura.eta.chatbot.view.lesson;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.chatbot.view.util.ViewUtils;
import com.hydroyura.eta.shared.api.Glyphs;

import java.util.List;

import static com.hydroyura.eta.chatbot.view.Messages.CHOOSE_LESSON_TO_FINISH;
import static com.hydroyura.eta.chatbot.view.Messages.LLM_RATE_LIMIT_EXCEEDED;
import static com.hydroyura.eta.chatbot.view.util.ViewUtils.createCallbackData;

public class LessonView {

    public static ActionResult lessonKeyboard(String message) {
        return lessonKeyboard(message, null);
    }

    public static ActionResult lessonKeyboard(String message, Integer cleanupMessageId) {
        var keyboard = List.of(
                List.of(Buttons.FINISH_LESSON)
        );
        return new ActionResult.TextWithReplyKeyboard(message, keyboard, cleanupMessageId);
    }

    public static ActionResult rateLimitExceeded() {
        return lessonKeyboard(LLM_RATE_LIMIT_EXCEEDED);
    }

    public static ActionResult finishMenuWithKeyBoard(String date, long duration, List<String> wordValues,
            String studentName) {
        return finishMenuWithKeyBoard(date, duration, wordValues, studentName, null);
    }

    public static ActionResult finishMenuWithKeyBoard(String date, long duration, List<String> wordValues,
            String studentName, Integer cleanupMessageId) {
        var summary = Glyphs.LESSON_FINISH + " Урок завершён\n"
                + Glyphs.DATE + " Дата: %s\n"
                + Glyphs.DURATION + " Длительность: %d мин\n"
                + Glyphs.NOTE + " Слова: %s\n"
                + Glyphs.STUDENT + " Ученик: %s";
        summary = summary.formatted(date, duration,
                wordValues.isEmpty() ? "—" : String.join(", ", wordValues), studentName);

        var keyboard = List.of(
                List.of(new ActionResult.InlineButton(Buttons.START_LESSON, createCallbackData(Callbacks.ACTION,
                        Callbacks.START_LESSON))),
                List.of(new ActionResult.InlineButton(Buttons.DETAILS, createCallbackData(Callbacks.ACTION,
                        Callbacks.DETAILS))),
                List.of(new ActionResult.InlineButton(Buttons.EXERCISE, createCallbackData(Callbacks.ACTION,
                        Callbacks.EXERCISE))),
                List.of(new ActionResult.InlineButton(Buttons.BACK, createCallbackData(Callbacks.ACTION,
                        Callbacks.BACK)))
        );
        return new ActionResult.TextWithInlineKeyboard(summary, keyboard, cleanupMessageId);
    }

    /**
     * Экран выбора урока для завершения при нескольких активных уроках (design D9).
     */
    public static ActionResult finishChoice(List<ActiveLessonEntry> activeLessons) {
        var keyboard = activeLessons.stream()
                .map(lesson -> List.of(new ActionResult.InlineButton(
                        ViewUtils.truncateButtonLabel(Buttons.FINISH_LESSON_FOR.formatted(lesson.studentName())),
                        createCallbackData(Callbacks.LESSON, Callbacks.FINISH, lesson.lessonId()))))
                .toList();
        return new ActionResult.TextWithInlineKeyboard(CHOOSE_LESSON_TO_FINISH, keyboard);
    }

}
