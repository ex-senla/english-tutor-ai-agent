package com.hydroyura.eta.chatbot.view.exercise;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.view.Callbacks;

import java.util.List;

import static com.hydroyura.eta.chatbot.view.Messages.CHOOSE_EXERCISE_TYPE_HINT;
import static com.hydroyura.eta.chatbot.view.Messages.FILL_IN_THE_BLANK;
import static com.hydroyura.eta.chatbot.view.Messages.MATCHING;
import static com.hydroyura.eta.chatbot.view.Messages.MULTIPLE_CHOICE;
import static com.hydroyura.eta.chatbot.view.Messages.OPEN_CLOZE;
import static com.hydroyura.eta.chatbot.view.Messages.SENTENCE_TRANSFORMATION;
import static com.hydroyura.eta.chatbot.view.util.ViewUtils.createCallbackData;

public class ExerciseView {

    public static ActionResult exerciseTypeEdit(int messageId) {
        var keyboard = List.of(
                List.of(new ActionResult.InlineButton(FILL_IN_THE_BLANK, createCallbackData(Callbacks.EXERCISE,
                        Callbacks.FILL_IN_THE_BLANK))),
                List.of(new ActionResult.InlineButton(MULTIPLE_CHOICE, createCallbackData(Callbacks.EXERCISE,
                        Callbacks.MULTIPLE_CHOICE))),
                List.of(new ActionResult.InlineButton(OPEN_CLOZE, createCallbackData(Callbacks.EXERCISE,
                        Callbacks.OPEN_CLOZE))),
                List.of(new ActionResult.InlineButton(SENTENCE_TRANSFORMATION, createCallbackData(Callbacks.EXERCISE,
                        Callbacks.SENTENCE_TRANSFORMATION))),
                List.of(new ActionResult.InlineButton(MATCHING, createCallbackData(Callbacks.EXERCISE,
                        Callbacks.MATCHING)))
        );
        return new ActionResult.EditMessageText(messageId, CHOOSE_EXERCISE_TYPE_HINT, keyboard);
    }

}
