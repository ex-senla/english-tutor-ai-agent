package com.hydroyura.eta.chatbot.view.exercise;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.exercise.api.exercise.ExerciseDto;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.exercise.ReviewTopic;
import com.hydroyura.eta.shared.api.Glyphs;
import java.util.ArrayList;
import java.util.List;

import static com.hydroyura.eta.chatbot.view.Messages.EXERCISE_REMARK_PROMPT;
import static com.hydroyura.eta.chatbot.view.Messages.EXERCISE_REVIEW_HEADER;
import static com.hydroyura.eta.chatbot.view.Messages.EXERCISE_REVIEW_HINT;
import static com.hydroyura.eta.chatbot.view.Messages.EXERCISE_REVIEW_HINT_NO_REMARK;
import static com.hydroyura.eta.chatbot.view.util.ViewUtils.createCallbackData;

/**
 * View ревью-цикла упражнения: показ пунктов и ожидаемых ответов с кнопками «Одобрить» /
 * «Замечание». Длинный текст разбивается на несколько сообщений, клавиатура — на последнем.
 * Замечание предлагается только для доступных LLM-типов.
 */
public final class ExerciseReviewView {

    private static final int TELEGRAM_MESSAGE_TEXT_LIMIT = 4096;

    private ExerciseReviewView() {
    }

    public static ActionResult review(ExerciseDto exercise) {
        return messages(buildReviewText(exercise), exercise.type());
    }

    public static ActionResult reviewWithMessage(ExerciseDto exercise, String message) {
        return messages(message + "\n\n" + buildReviewText(exercise), exercise.type());
    }

    public static ActionResult remarkPrompt() {
        return new ActionResult.TextResponse(EXERCISE_REMARK_PROMPT);
    }

    private static ActionResult messages(String text, ExerciseType type) {
        var chunks = split(text);
        var messages = new ArrayList<ActionResult.TextMessage>();
        for (var i = 0; i < chunks.size(); i++) {
            var keyboard = i == chunks.size() - 1 ? reviewKeyboard(type) : List.<List<ActionResult.InlineButton>>of();
            messages.add(new ActionResult.TextMessage(chunks.get(i), keyboard));
        }
        return new ActionResult.TextMessages(messages);
    }

    private static List<List<ActionResult.InlineButton>> reviewKeyboard(ExerciseType type) {
        var firstRow = new ArrayList<ActionResult.InlineButton>();
        firstRow.add(new ActionResult.InlineButton(Glyphs.CONFIRM + " Одобрить",
                createCallbackData(Callbacks.EXERCISE_REVIEW, Callbacks.EXERCISE_REVIEW_APPROVE)));
        if (canRemark(type)) {
            firstRow.add(new ActionResult.InlineButton(Glyphs.REMARK + " Замечание",
                    createCallbackData(Callbacks.EXERCISE_REVIEW, Callbacks.EXERCISE_REVIEW_REMARK)));
        }
        return List.of(
                List.copyOf(firstRow),
                List.of(
                        new ActionResult.InlineButton(Glyphs.RATING_GOOD + " Хорошо",
                                createCallbackData(Callbacks.EXERCISE_REVIEW, Callbacks.EXERCISE_REVIEW_GOOD)),
                        new ActionResult.InlineButton(Glyphs.RATING_BAD + " Плохо",
                                createCallbackData(Callbacks.EXERCISE_REVIEW, Callbacks.EXERCISE_REVIEW_BAD))));
    }

    private static String buildReviewText(ExerciseDto exercise) {
        var type = exercise.type();
        var sb = new StringBuilder();
        sb.append(EXERCISE_REVIEW_HEADER).append("\n");
        sb.append(ExerciseView.typeLabel(type)).append("\n");
        if (exercise.topic() instanceof ReviewTopic) {
            sb.append("Тема: ").append(ReviewTopic.LABEL).append("\n");
        }
        sb.append("\n");

        for (var i = 0; i < exercise.items().size(); i++) {
            var item = exercise.items().get(i);
            sb.append(i + 1).append(". ").append(item.sentence()).append("\n");
            if (type.usesLlm() && !item.options().isEmpty()) {
                sb.append("   Варианты: ").append(String.join(", ", item.options())).append("\n");
            }
            sb.append("   ").append(Glyphs.VERDICT_CORRECT).append(" Ответ: ")
                    .append(item.correctAnswer()).append("\n\n");
        }
        sb.append(canRemark(type) ? EXERCISE_REVIEW_HINT : EXERCISE_REVIEW_HINT_NO_REMARK);
        return sb.toString();
    }

    private static boolean canRemark(ExerciseType type) {
        return type.isGenerationAllowed() && type.usesLlm();
    }

    private static List<String> split(String text) {
        var chunks = new ArrayList<String>();
        var lines = text.split("\n", -1);
        var current = new StringBuilder();

        for (var line : lines) {
            if (!current.isEmpty() && current.length() + line.length() + 1 > TELEGRAM_MESSAGE_TEXT_LIMIT) {
                chunks.add(current.toString());
                current = new StringBuilder();
            }
            if (!current.isEmpty()) {
                current.append("\n");
            }
            current.append(line);
        }
        if (!current.isEmpty()) {
            chunks.add(current.toString());
        }
        return chunks;
    }
}
