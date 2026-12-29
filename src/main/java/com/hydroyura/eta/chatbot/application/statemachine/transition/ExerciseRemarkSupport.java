package com.hydroyura.eta.chatbot.application.statemachine.transition;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.exercise.ExerciseReviewView;
import com.hydroyura.eta.exercise.api.exercise.ExerciseDto;
import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.exercise.FindExercise;
import java.util.Optional;
import lombok.RequiredArgsConstructor;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_FLOW_KEYS;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_TYPE;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_SELECTION_KEYS;
import static com.hydroyura.eta.chatbot.view.Messages.EXERCISE_REMARK_UNAVAILABLE;

@RequiredArgsConstructor
public class ExerciseRemarkSupport {

    private final FindExercise findExercise;

    private final StudentOptionsSupport studentOptionsSupport;

    public Optional<ActionResult> rejectUnavailable(Chat chat) {
        var previous = previousExercise(chat);
        var chatType = chat.get(EXERCISE_TYPE, ExerciseType.class);
        if ((chatType != null && !chatType.isGenerationAllowed())
                || (previous != null && !previous.type().isGenerationAllowed())
                || (chatType == null && previous == null)) {
            return Optional.of(restore(chat, previous, EXERCISE_REMARK_UNAVAILABLE));
        }
        if (chatType == null) {
            chat.put(EXERCISE_TYPE, previous.type());
        }
        return Optional.empty();
    }

    public ActionResult previousReviewWithMessage(Chat chat, String message) {
        return restore(chat, previousExercise(chat), message);
    }

    private ExerciseDto previousExercise(Chat chat) {
        var id = chat.get(EXERCISE_ID, ExerciseId.class);
        return id == null ? null : findExercise.findById(id).orElse(null);
    }

    private ActionResult restore(Chat chat, ExerciseDto previous, String message) {
        if (previous == null) {
            chat.removeAll(EXERCISE_FLOW_KEYS);
            chat.removeAll(WORD_SELECTION_KEYS);
            chat.updateState(ChatState.STUDENT_OPTIONS);
            return new ActionResult.TextWithInlineKeyboard(message, studentOptionsSupport.keyboard(chat));
        }
        chat.updateState(ChatState.EXERCISE_REVIEW);
        return ExerciseReviewView.reviewWithMessage(previous, message);
    }
}
