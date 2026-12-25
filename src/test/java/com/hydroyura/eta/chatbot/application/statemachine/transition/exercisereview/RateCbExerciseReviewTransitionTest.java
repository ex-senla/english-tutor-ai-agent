package com.hydroyura.eta.chatbot.application.statemachine.transition.exercisereview;

import com.hydroyura.eta.chatbot.application.statemachine.transition.ChatTeacherResolver;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseNotFoundException;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.exercise.FeedbackRating;
import com.hydroyura.eta.exercise.api.exercise.RateExercise;
import com.hydroyura.eta.exercise.api.exercise.RateExerciseCommand;
import com.hydroyura.eta.exercise.api.exercise.RateExerciseResult;
import com.hydroyura.eta.teacher.api.teacher.FindTeacher;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_THEMATIC_TOPIC;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_TOPIC;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_TYPE;
import static com.hydroyura.eta.chatbot.view.Messages.EXERCISE_FEEDBACK_SAVED_BAD;
import static com.hydroyura.eta.chatbot.view.Messages.EXERCISE_FEEDBACK_SAVED_GOOD;
import static com.hydroyura.eta.chatbot.view.Messages.USE_BUTTONS_BELOW;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class RateCbExerciseReviewTransitionTest {

    private static final TeacherId TEACHER_ID = TeacherId.generate();

    private RateExercise rateExercise;

    private FindTeacher findTeacher;

    private ChatTeacherResolver resolver;

    @BeforeEach
    void setUp() {
        rateExercise = mock(RateExercise.class);
        findTeacher = mock(FindTeacher.class);
        when(findTeacher.findByTelegramChatId(1L)).thenReturn(Optional.of(TEACHER_ID));
        resolver = new ChatTeacherResolver(findTeacher);
        when(rateExercise.execute(any())).thenAnswer(invocation -> {
            var command = (RateExerciseCommand) invocation.getArgument(0);
            return new RateExerciseResult(command.rating(), ExerciseType.FILL_IN_THE_BLANK, true);
        });
    }

    @ParameterizedTest
    @EnumSource(FeedbackRating.class)
    void shouldSaveRatingAndReturnConfirmationWithoutMutatingChat(FeedbackRating rating) {
        var chat = reviewChat();
        var exerciseId = chat.get(EXERCISE_ID, ExerciseId.class);
        var stateBefore = chat.getState();
        var contextBefore = chat.contextView();
        var transition = transition(rating);

        var result = transition.transit(chat, Action.callback(callbackPayload(rating), 42));

        assertThat(result).isEqualTo(new ActionResult.TextResponse(confirmation(rating)));
        assertThat(chat.getState()).isEqualTo(stateBefore).isEqualTo(ChatState.EXERCISE_REVIEW);
        assertThat(chat.contextView()).isEqualTo(contextBefore);
        assertThat(chat.contextView()).containsKeys(EXERCISE_ID.getValue(), EXERCISE_TYPE.getValue(),
                EXERCISE_TOPIC.getValue(), EXERCISE_THEMATIC_TOPIC.getValue());
        verify(rateExercise).execute(new RateExerciseCommand(exerciseId, TEACHER_ID, rating));
    }

    @Test
    void callbackMessageIdShouldBeIgnored() {
        var transition = transition(FeedbackRating.GOOD);

        var first = transition.transit(reviewChat(), Action.callback("exreview:good", 1));
        var second = transition.transit(reviewChat(), Action.callback("exreview:good", 999));

        assertThat(first).isEqualTo(second).isEqualTo(
                new ActionResult.TextResponse(EXERCISE_FEEDBACK_SAVED_GOOD));
    }

    @Test
    void shouldFallBackWhenExerciseNotFound() {
        var chat = reviewChat();
        var exerciseId = chat.get(EXERCISE_ID, ExerciseId.class);
        var contextBefore = chat.contextView();
        doThrow(new ExerciseNotFoundException(exerciseId)).when(rateExercise).execute(any());

        var result = transition(FeedbackRating.BAD).transit(chat, Action.callback("exreview:bad", 1));

        assertThat(result).isEqualTo(new ActionResult.TextResponse(USE_BUTTONS_BELOW));
        assertThat(chat.getState()).isEqualTo(ChatState.EXERCISE_REVIEW);
        assertThat(chat.contextView()).isEqualTo(contextBefore);
    }

    @Test
    void shouldFallBackWithoutCallingUseCaseWhenExerciseIdIsMissing() {
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.EXERCISE_REVIEW);
        chat.put(EXERCISE_TYPE, ExerciseType.FILL_IN_THE_BLANK);
        var contextBefore = chat.contextView();

        var result = transition(FeedbackRating.GOOD).transit(chat, Action.callback("exreview:good", 1));

        assertThat(result).isEqualTo(new ActionResult.TextResponse(USE_BUTTONS_BELOW));
        assertThat(chat.getState()).isEqualTo(ChatState.EXERCISE_REVIEW);
        assertThat(chat.contextView()).isEqualTo(contextBefore);
        verifyNoInteractions(rateExercise, findTeacher);
    }

    private RateCbExerciseReviewTransition transition(FeedbackRating rating) {
        return new RateCbExerciseReviewTransition(rating, rateExercise, resolver, confirmation(rating));
    }

    private static String confirmation(FeedbackRating rating) {
        return rating == FeedbackRating.GOOD ? EXERCISE_FEEDBACK_SAVED_GOOD : EXERCISE_FEEDBACK_SAVED_BAD;
    }

    private static String callbackPayload(FeedbackRating rating) {
        return rating == FeedbackRating.GOOD ? "exreview:good" : "exreview:bad";
    }

    private static Chat reviewChat() {
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.EXERCISE_REVIEW);
        chat.put(EXERCISE_ID, ExerciseId.generate());
        chat.put(EXERCISE_TYPE, ExerciseType.FILL_IN_THE_BLANK);
        chat.put(EXERCISE_TOPIC, new CatalogTopic("present-simple"));
        chat.put(EXERCISE_THEMATIC_TOPIC, "Travel");
        return chat;
    }
}
