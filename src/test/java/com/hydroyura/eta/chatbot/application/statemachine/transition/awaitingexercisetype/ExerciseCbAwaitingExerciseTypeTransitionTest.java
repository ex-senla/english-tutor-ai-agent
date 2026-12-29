package com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisetype;

import com.hydroyura.eta.chatbot.application.statemachine.transition.AccessTestFixtures;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseTopic;
import com.hydroyura.eta.exercise.api.exercise.NoTopic;
import com.hydroyura.eta.exercise.api.exercise.TopicAccess;
import java.util.Optional;
import java.util.Set;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_TOPIC;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_THEMATIC_TOPIC;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_TYPE;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_NAME;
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

    @ParameterizedTest
    @ValueSource(strings = {"opencloze",
            "sentencetransformation"})
    void shouldRecognizeRemovedPayloadAndKeepSelection(String payload) {
        var support = mock(TopicFlowSupport.class);
        var transition = new ExerciseCbAwaitingExerciseTypeTransition(support);
        var chat = chat();
        var before = chat.contextView();

        for (int attempt = 0; attempt < 2; attempt++) {
            var result = transition.transit(chat, Action.callback("exercise:" + payload, 1));
            assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithInlineKeyboard.class,
                    response -> assertThat(response.text()).startsWith("Этот формат недоступен"));
            assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_TYPE);
            assertThat(chat.contextView()).isEqualTo(before);
        }
        org.mockito.Mockito.verifyNoInteractions(support);
    }

    @Test
    void shouldMapMatchingPayloadStraightToWordSelectionWithoutTopicSteps() {
        var transition = new ExerciseCbAwaitingExerciseTypeTransition(support());
        var chat = chat();
        var studentId = com.hydroyura.eta.student.api.student.StudentId.generate();
        var dictionaryId = DictionaryId.generate();
        chat.put(SELECTED_STUDENT_ID, studentId.value().toString());
        chat.put(SELECTED_STUDENT_NAME, "Anna");
        chat.put(EXERCISE_THEMATIC_TOPIC, "Travel");
        var studentQuery = mock(StudentQuery.class);
        var findWords = mock(FindWords.class);
        when(studentQuery.getDictionaryId(studentId)).thenReturn(Optional.of(dictionaryId));
        when(findWords.findByDictionaryId(dictionaryId)).thenReturn(Set.of(
                new com.hydroyura.eta.dictionary.api.word.WordProjection(WordInfoId.generate(), "apple",
                        List.of("яблоко"), com.hydroyura.eta.dictionary.api.word.PartOfSpeech.NOUN,
                        com.hydroyura.eta.dictionary.api.word.WordStatus.IN_PROGRESS)));
        var helper = new TopicFlowSupport(studentQuery, findWords, exerciseTopics(), new ChatbotPaginationProperties(),
                new ExerciseWordSelectionSupport(studentQuery, findWords, new ChatbotPaginationProperties()),
                mock(TopicAccess.class), AccessTestFixtures.resolver());

        var result = new ExerciseCbAwaitingExerciseTypeTransition(helper)
                .transit(chat, Action.callback("exercise:matching", 5));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_WORD_SELECTION);
        assertThat(chat.get(EXERCISE_TYPE, ExerciseType.class)).isEqualTo(ExerciseType.MATCHING);
        assertThat(chat.get(EXERCISE_TOPIC, ExerciseTopic.class)).isEqualTo(NoTopic.INSTANCE);
        assertThat(chat.contextView()).doesNotContainKey(EXERCISE_THEMATIC_TOPIC.getValue());
        assertThat(result).isInstanceOf(ActionResult.TextWithInlineKeyboard.class);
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
        return new TopicFlowSupport(studentQuery, findWords, exerciseTopics(), new ChatbotPaginationProperties(),
                new ExerciseWordSelectionSupport(studentQuery, findWords, new ChatbotPaginationProperties()),
                mock(TopicAccess.class), AccessTestFixtures.resolver());
    }

    private ExerciseTopics exerciseTopics() {
        var exerciseTopics = mock(ExerciseTopics.class);
        when(exerciseTopics.roots()).thenReturn(List.of());
        return exerciseTopics;
    }

    private Chat chat() {
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.AWAITING_EXERCISE_TYPE);
        return chat;
    }
}
