package com.hydroyura.eta.chatbot.view.exercise;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.view.Callbacks;

import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static com.hydroyura.eta.chatbot.view.Messages.CHOOSE_EXERCISE_TYPE_HINT;
import static com.hydroyura.eta.chatbot.view.Messages.EXERCISE_TYPE_UNAVAILABLE;
import static com.hydroyura.eta.chatbot.view.Messages.FILL_IN_THE_BLANK;
import static com.hydroyura.eta.chatbot.view.Messages.MATCHING;
import static com.hydroyura.eta.chatbot.view.Messages.MULTIPLE_CHOICE;
import static com.hydroyura.eta.chatbot.view.Messages.OPEN_CLOZE;
import static com.hydroyura.eta.chatbot.view.Messages.SENTENCE_TRANSFORMATION;
import static com.hydroyura.eta.chatbot.view.util.ViewUtils.createCallbackData;

public class ExerciseView {

    public static ActionResult exerciseTypeEdit(int messageId) {
        return new ActionResult.EditMessageText(messageId, CHOOSE_EXERCISE_TYPE_HINT, keyboard());
    }

    public static ActionResult exerciseTypeUnavailable() {
        return new ActionResult.TextWithInlineKeyboard(EXERCISE_TYPE_UNAVAILABLE + "\n\n" + CHOOSE_EXERCISE_TYPE_HINT,
                keyboard());
    }

    public static Optional<ExerciseType> typeForPayload(String payload) {
        return Arrays.stream(ExerciseType.values()).filter(type -> payload(type).equals(payload)).findFirst();
    }

    static String typeLabel(ExerciseType type) {
        return switch (type) {
            case FILL_IN_THE_BLANK -> FILL_IN_THE_BLANK;
            case MULTIPLE_CHOICE -> MULTIPLE_CHOICE;
            case OPEN_CLOZE -> OPEN_CLOZE;
            case SENTENCE_TRANSFORMATION -> SENTENCE_TRANSFORMATION;
            case MATCHING -> MATCHING;
        };
    }

    private static String payload(ExerciseType type) {
        return switch (type) {
            case FILL_IN_THE_BLANK -> Callbacks.FILL_IN_THE_BLANK;
            case MULTIPLE_CHOICE -> Callbacks.MULTIPLE_CHOICE;
            case OPEN_CLOZE -> Callbacks.OPEN_CLOZE;
            case SENTENCE_TRANSFORMATION -> Callbacks.SENTENCE_TRANSFORMATION;
            case MATCHING -> Callbacks.MATCHING;
        };
    }

    private static List<List<ActionResult.InlineButton>> keyboard() {
        return ExerciseType.generationTypes().stream()
                .map(type -> List.of(new ActionResult.InlineButton(typeLabel(type),
                        createCallbackData(Callbacks.EXERCISE, payload(type)))))
                .toList();
    }
}
