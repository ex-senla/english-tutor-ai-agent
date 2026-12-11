package com.hydroyura.eta.chatbot.application.statemachine.transition.exercisereview;

import com.hydroyura.eta.chatbot.application.config.properties.ChatbotExerciseGenerationProperties;
import com.hydroyura.eta.chatbot.application.statemachine.transition.LlmRateLimitSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexerciseremark.InputAwaitingExerciseRemarkTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisewordselection.ExerciseWordSelectionSupport;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.CustomTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseDto;
import com.hydroyura.eta.exercise.api.exercise.ExerciseGenerationException;
import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseItem;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.exercise.FindExercise;
import com.hydroyura.eta.exercise.api.exercise.GenerateExercise;
import com.hydroyura.eta.exercise.api.exercise.GenerateExerciseCommand;
import com.hydroyura.eta.exercise.api.interactive.PublishInteractiveExercise;
import com.hydroyura.eta.exercise.api.interactive.PublishedInteractiveExercise;
import com.hydroyura.eta.exercise.domain.exercise.ExerciseStatus;
import com.hydroyura.eta.generator.api.document.ExercisePdfBundle;
import com.hydroyura.eta.generator.api.document.ExercisePdfDocument;
import com.hydroyura.eta.generator.api.document.GenerateExercisePdf;
import com.hydroyura.eta.student.api.student.CefrLevel;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_TOPIC;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_TYPE;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_NAME;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_SELECTION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ExerciseReviewTransitionTest {

    @Test
    void approveShouldPublishAndSendPdfAndResetToStudentOptions() {
        var publish = mock(PublishInteractiveExercise.class);
        var support = mock(ExerciseWordSelectionSupport.class);
        var findExercise = mock(FindExercise.class);
        var generateExercisePdf = mock(GenerateExercisePdf.class);

        when(publish.execute(any())).thenReturn(new PublishedInteractiveExercise(
                "http://localhost:8080/exercises/tok"));
        when(support.dictionaryId(any())).thenReturn(DictionaryId.generate());
        when(support.cefrLevel(any())).thenReturn(CefrLevel.B1);
        when(support.selectedWords(any())).thenReturn(List.of());

        var chat = reviewChat();
        var previousId = chat.get(EXERCISE_ID, ExerciseId.class);
        when(findExercise.findById(previousId)).thenReturn(Optional.of(exercise()));
        when(generateExercisePdf.execute(any())).thenReturn(new ExercisePdfBundle(
                new ExercisePdfDocument("exercise.pdf", new byte[] {1}),
                new ExercisePdfDocument("answers.pdf", new byte[] {2})));

        var result = new ApproveCbExerciseReviewTransition(publish, support, findExercise, generateExercisePdf)
                .transit(chat, Action.callback("exreview:approve", 1));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(chat.get(EXERCISE_ID, ExerciseId.class)).isNull();
        assertThat(chat.getStringSet(WORD_SELECTION)).isNull();
        assertThat(result).isInstanceOf(ActionResult.SendDocuments.class);
        assertThat(((ActionResult.SendDocuments) result).documents()).hasSize(2);
        assertThat(((ActionResult.SendDocuments) result).text()).contains(
                "http://localhost:8080/exercises/tok");

        var captor = ArgumentCaptor.forClass(
                com.hydroyura.eta.exercise.api.interactive.PublishInteractiveExerciseCommand.class);
        verify(publish).execute(captor.capture());
        assertThat(captor.getValue().exerciseId()).isEqualTo(previousId);
    }

    @Test
    void remarkShouldEnterAwaitingRemark() {
        var chat = reviewChat();

        var result = new RemarkCbExerciseReviewTransition().transit(chat, Action.callback("exreview:remark", 1));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_REMARK);
        assertThat(result).isInstanceOf(ActionResult.TextResponse.class);
    }

    @Test
    void remarkInputShouldRegenerateAndEnterReview() {
        var generate = mock(GenerateExercise.class);
        var support = mock(ExerciseWordSelectionSupport.class);
        var findExercise = mock(FindExercise.class);
        var properties = new ChatbotExerciseGenerationProperties();
        when(support.dictionaryId(any())).thenReturn(DictionaryId.generate());
        when(support.cefrLevel(any())).thenReturn(CefrLevel.B1);
        when(support.selectedWordIds(any())).thenReturn(Set.of());
        when(generate.execute(any())).thenReturn(exercise());

        var chat = reviewChat();
        var transition = new InputAwaitingExerciseRemarkTransition(generate, support, findExercise, properties,
                allowingSupport());

        var result = transition.transit(chat, new Action.Input("сделай про путешествия"));

        assertThat(chat.getState()).isEqualTo(ChatState.EXERCISE_REVIEW);
        assertThat(result).isInstanceOf(ActionResult.TextMessages.class);

        var captor = ArgumentCaptor.forClass(GenerateExerciseCommand.class);
        verify(generate).execute(captor.capture());
        assertThat(captor.getValue().remark()).isEqualTo("сделай про путешествия");
    }

    @Test
    void remarkInputErrorShouldKeepPreviousReview() {
        var generate = mock(GenerateExercise.class);
        var support = mock(ExerciseWordSelectionSupport.class);
        var findExercise = mock(FindExercise.class);
        var properties = new ChatbotExerciseGenerationProperties();
        properties.setErrorMessage("ошибка генерации");
        when(support.dictionaryId(any())).thenReturn(DictionaryId.generate());
        when(support.cefrLevel(any())).thenReturn(CefrLevel.B1);
        when(support.selectedWordIds(any())).thenReturn(Set.of());
        when(generate.execute(any())).thenThrow(new ExerciseGenerationException("AI down"));

        var chat = reviewChat();
        var previousId = chat.get(EXERCISE_ID, ExerciseId.class);
        when(findExercise.findById(previousId)).thenReturn(Optional.of(exercise()));

        var transition = new InputAwaitingExerciseRemarkTransition(generate, support, findExercise, properties,
                allowingSupport());

        var result = transition.transit(chat, new Action.Input("сделай про путешествия"));

        assertThat(chat.getState()).isEqualTo(ChatState.EXERCISE_REVIEW);
        assertThat(chat.get(EXERCISE_ID, ExerciseId.class)).isEqualTo(previousId);
        assertThat(result).isInstanceOf(ActionResult.TextMessages.class);
        assertThat(((ActionResult.TextMessages) result).messages().get(0).text()).contains("ошибка генерации");
    }

    private Chat reviewChat() {
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.EXERCISE_REVIEW);
        chat.put(SELECTED_STUDENT_ID, "00000000-0000-0000-0000-000000000001");
        chat.put(SELECTED_STUDENT_NAME, "Anna");
        chat.put(EXERCISE_TYPE, ExerciseType.FILL_IN_THE_BLANK);
        chat.put(EXERCISE_TOPIC, new CatalogTopic("present-simple"));
        chat.put(EXERCISE_ID, ExerciseId.generate());
        chat.putStringSet(WORD_SELECTION, Set.of());
        return chat;
    }

    private LlmRateLimitSupport allowingSupport() {
        var support = mock(LlmRateLimitSupport.class);
        when(support.allowed(any(), any(), any())).thenReturn(true);
        return support;
    }

    private ExerciseDto exercise() {
        return new ExerciseDto(ExerciseId.generate(), ExerciseType.FILL_IN_THE_BLANK, new CustomTopic("Animals"), null,
                "content", List.of("eat"), List.of(new ExerciseItem("I ___ an apple.", List.of(), "eat")),
                ExerciseStatus.GENERATED);
    }
}
