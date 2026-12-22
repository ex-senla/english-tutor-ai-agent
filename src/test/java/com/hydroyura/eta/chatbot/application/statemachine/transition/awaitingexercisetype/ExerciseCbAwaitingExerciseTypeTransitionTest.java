package com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisetype;

import com.hydroyura.eta.chatbot.application.statemachine.transition.AccessTestFixtures;
import com.hydroyura.eta.exercise.api.exercise.TopicAccess;
import com.hydroyura.eta.chatbot.application.config.properties.ChatbotPaginationProperties;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisetopic.TopicFlowSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisewordselection.ExerciseWordSelectionSupport;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.dictionary.api.dictionary.FindWords;
import com.hydroyura.eta.exercise.api.exercise.ExerciseTopics;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.student.api.student.StudentQuery;
import java.util.List;
import org.junit.jupiter.api.Test;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_TYPE;
import static com.hydroyura.eta.chatbot.view.Messages.CHOOSE_EXERCISE_TYPE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ExerciseCbAwaitingExerciseTypeTransitionTest {

    @Test
    void shouldMapFillInTheBlankPayloadAndEnterTopicSelection() {
        var transition = new ExerciseCbAwaitingExerciseTypeTransition(support());
        var chat = chat();

        var result = transition.transit(chat, Action.callback("exercise" + ":" + "fillintheblank", 1));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_TOPIC);
        assertThat(chat.get(EXERCISE_TYPE, ExerciseType.class)).isEqualTo(ExerciseType.FILL_IN_THE_BLANK);
        assertThat(result).isNotNull();
    }

    @Test
    void shouldMapMultipleChoicePayloadAndEnterTopicSelection() {
        var transition = new ExerciseCbAwaitingExerciseTypeTransition(support());
        var chat = chat();

        var result = transition.transit(chat, Action.callback("exercise" + ":" + "multiplechoice", 1));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_TOPIC);
        assertThat(chat.get(EXERCISE_TYPE, ExerciseType.class)).isEqualTo(ExerciseType.MULTIPLE_CHOICE);
        assertThat(result).isNotNull();
    }

    @Test
    void shouldRepromptOnUnknownPayloadWithoutChangingState() {
        var transition = new ExerciseCbAwaitingExerciseTypeTransition(support());
        var chat = chat();

        var result = transition.transit(chat, Action.callback("exercise" + ":" + "unknown", 1));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_TYPE);
        assertThat(result).isInstanceOf(ActionResult.TextResponse.class);
        assertThat(((ActionResult.TextResponse) result).text()).isEqualTo(CHOOSE_EXERCISE_TYPE);
    }

    private TopicFlowSupport support() {
        var studentQuery = mock(StudentQuery.class);
        var findWords = mock(FindWords.class);
        var exerciseTopics = mock(ExerciseTopics.class);
        when(exerciseTopics.roots()).thenReturn(List.of());
        return new TopicFlowSupport(studentQuery, findWords, exerciseTopics, new ChatbotPaginationProperties(),
                new ExerciseWordSelectionSupport(studentQuery, findWords, new ChatbotPaginationProperties()),
                mock(TopicAccess.class), AccessTestFixtures.resolver());
    }

    private Chat chat() {
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.AWAITING_EXERCISE_TYPE);
        return chat;
    }
}
