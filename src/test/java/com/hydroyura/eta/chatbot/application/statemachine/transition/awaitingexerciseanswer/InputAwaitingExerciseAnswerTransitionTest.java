package com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexerciseanswer;

import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.CheckExercise;
import com.hydroyura.eta.exercise.api.exercise.CheckExerciseResult;
import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import org.junit.jupiter.api.Test;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_THEMATIC_TOPIC;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_TOPIC;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_TYPE;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_NAME;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class InputAwaitingExerciseAnswerTransitionTest {

    @Test
    void successfulAnswerShouldClearExerciseFlowKeysIncludingThematicTopic() {
        var checkExercise = mock(CheckExercise.class);
        var exerciseId = ExerciseId.generate();
        when(checkExercise.execute(any())).thenReturn(new CheckExerciseResult(true, "OK", null));

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.AWAITING_EXERCISE_ANSWER);
        chat.put(EXERCISE_ID, exerciseId);
        chat.put(EXERCISE_TYPE, ExerciseType.FILL_IN_THE_BLANK);
        chat.put(EXERCISE_TOPIC, new CatalogTopic("present-simple"));
        chat.put(EXERCISE_THEMATIC_TOPIC, "Travel");
        chat.put(SELECTED_STUDENT_NAME, "Anna");

        var transition = new InputAwaitingExerciseAnswerTransition(checkExercise);
        var result = transition.transit(chat, new Action.Input("answer"));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(chat.contextView()).doesNotContainKeys(
                EXERCISE_ID.getValue(),
                EXERCISE_TYPE.getValue(),
                EXERCISE_TOPIC.getValue(),
                EXERCISE_THEMATIC_TOPIC.getValue());
        assertThat(chat.get(SELECTED_STUDENT_NAME, String.class)).isEqualTo("Anna");
        assertThat(result).isInstanceOf(ActionResult.TextWithInlineKeyboard.class);
    }
}
