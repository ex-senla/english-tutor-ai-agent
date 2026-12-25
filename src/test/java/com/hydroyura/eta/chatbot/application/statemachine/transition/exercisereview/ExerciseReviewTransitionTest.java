package com.hydroyura.eta.chatbot.application.statemachine.transition.exercisereview;

import com.hydroyura.eta.chatbot.application.config.properties.ChatbotExerciseGenerationProperties;
import com.hydroyura.eta.chatbot.application.statemachine.transition.LlmRateLimitSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.StudentOptionsSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.StudentOptionsTestFixture;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexerciseremark.InputAwaitingExerciseRemarkTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisewordselection.ExerciseWordSelectionSupport;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.CustomTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseDto;
import com.hydroyura.eta.exercise.api.exercise.ExerciseGenerationException;
import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseItem;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.exercise.FeedbackRating;
import com.hydroyura.eta.exercise.api.exercise.FindExercise;
import com.hydroyura.eta.exercise.api.exercise.RateExercise;
import com.hydroyura.eta.exercise.api.exercise.RateExerciseResult;
import com.hydroyura.eta.exercise.api.exercise.GenerateExercise;
import com.hydroyura.eta.exercise.api.exercise.GenerateExerciseCommand;
import com.hydroyura.eta.exercise.api.exercise.NoTopic;
import com.hydroyura.eta.exercise.api.exercise.ReviewTopic;
import com.hydroyura.eta.exercise.api.exercise.AccessTier;
import com.hydroyura.eta.exercise.api.exercise.TopicAccess;
import com.hydroyura.eta.exercise.api.exercise.TopicAccessDeniedException;
import com.hydroyura.eta.chatbot.application.statemachine.transition.AccessTestFixtures;
import com.hydroyura.eta.chatbot.application.statemachine.transition.ChatTeacherResolver;
import com.hydroyura.eta.teacher.api.teacher.SubscriptionPlan;
import com.hydroyura.eta.exercise.api.exercise.TopicUnavailableException;
import com.hydroyura.eta.exercise.application.topic.GrammarTopicCatalog;
import com.hydroyura.eta.exercise.api.interactive.PublishInteractiveExercise;
import com.hydroyura.eta.exercise.api.interactive.PublishedInteractiveExercise;
import com.hydroyura.eta.exercise.domain.exercise.ExerciseStatus;
import com.hydroyura.eta.generator.api.document.ExercisePdfBundle;
import com.hydroyura.eta.generator.api.document.ExercisePdfDocument;
import com.hydroyura.eta.generator.api.document.GenerateExercisePdf;
import com.hydroyura.eta.generator.api.document.PdfRenderException;
import com.hydroyura.eta.student.api.lesson.LessonId;
import com.hydroyura.eta.student.api.student.CefrLevel;
import com.hydroyura.eta.student.api.student.StudentId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ExerciseReviewTransitionTest {

    private static final StudentId STUDENT_ID = new StudentId(
            UUID.fromString("00000000-0000-0000-0000-000000000001"));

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
                new ExercisePdfDocument("exercise.pdf", new byte[]{1}),
                new ExercisePdfDocument("answers.pdf", new byte[]{2})));

        var result = new ApproveCbExerciseReviewTransition(publish, support, findExercise, generateExercisePdf,
                optionsSupport(false)).transit(chat, Action.callback("exreview:approve", 1));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(StudentOptionsTestFixture.lessonButtonLabel(result)).isEqualTo(Buttons.START_LESSON);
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
    void approveShouldRenderContinueLessonLabelWhenStudentHasActiveLesson() {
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
        when(findExercise.findById(any())).thenReturn(Optional.of(exercise()));
        when(generateExercisePdf.execute(any())).thenReturn(new ExercisePdfBundle(
                new ExercisePdfDocument("exercise.pdf", new byte[]{1}),
                new ExercisePdfDocument("answers.pdf", new byte[]{2})));

        var result = new ApproveCbExerciseReviewTransition(publish, support, findExercise, generateExercisePdf,
                optionsSupport(true)).transit(chat, Action.callback("exreview:approve", 1));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(StudentOptionsTestFixture.lessonButtonLabel(result)).isEqualTo(Buttons.CONTINUE_LESSON);
        assertThat(StudentOptionsTestFixture.lessonButtonCallbackData(result)).isEqualTo("action:startlesson");
        assertThat(chat.contextView()).containsOnlyKeys(SELECTED_STUDENT_ID.getValue(),
                SELECTED_STUDENT_NAME.getValue());
    }

    @Test
    void approveShouldRenderStartLessonLabelOnPdfError() {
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
        when(findExercise.findById(any())).thenReturn(Optional.of(exercise()));
        when(generateExercisePdf.execute(any())).thenThrow(new PdfRenderException("PDF down"));

        var result = new ApproveCbExerciseReviewTransition(publish, support, findExercise, generateExercisePdf,
                optionsSupport(false)).transit(chat, Action.callback("exreview:approve", 1));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(result).isInstanceOf(ActionResult.TextWithInlineKeyboard.class);
        assertThat(StudentOptionsTestFixture.lessonButtonLabel(result)).isEqualTo(Buttons.START_LESSON);
    }

    @Test
    void approveShouldRenderContinueLessonLabelOnPdfErrorWhenStudentHasActiveLesson() {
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
        when(findExercise.findById(any())).thenReturn(Optional.of(exercise()));
        when(generateExercisePdf.execute(any())).thenThrow(new PdfRenderException("PDF down"));

        var result = new ApproveCbExerciseReviewTransition(publish, support, findExercise, generateExercisePdf,
                optionsSupport(true)).transit(chat, Action.callback("exreview:approve", 1));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(result).isInstanceOf(ActionResult.TextWithInlineKeyboard.class);
        assertThat(StudentOptionsTestFixture.lessonButtonLabel(result)).isEqualTo(Buttons.CONTINUE_LESSON);
    }

    @Test
    void compositeShouldDispatchRatingCallbacksToRatingTransitions() {
        var approve = mock(ApproveCbExerciseReviewTransition.class);
        var remark = mock(RemarkCbExerciseReviewTransition.class);
        var good = mock(RateCbExerciseReviewTransition.class);
        var bad = mock(RateCbExerciseReviewTransition.class);
        when(approve.transit(any(), any())).thenReturn(new ActionResult.TextResponse("approve"));
        when(remark.transit(any(), any())).thenReturn(new ActionResult.TextResponse("remark"));
        when(good.transit(any(), any())).thenReturn(new ActionResult.TextResponse("good"));
        when(bad.transit(any(), any())).thenReturn(new ActionResult.TextResponse("bad"));
        var transition = new ExerciseReviewCbExerciseReviewTransition(approve, remark, good, bad);

        var chat = reviewChat();
        for (var entry : List.of(
                Map.entry("exreview:approve", "approve"),
                Map.entry("exreview:remark", "remark"),
                Map.entry("exreview:good", "good"),
                Map.entry("exreview:bad", "bad"))) {
            var callback = Action.callback(entry.getKey(), 1);
            var result = transition.transit(chat, callback);
            assertThat(((ActionResult.TextResponse) result).text()).isEqualTo(entry.getValue());
        }

        verify(approve).transit(any(), any());
        verify(remark).transit(any(), any());
        verify(good).transit(any(), any());
        verify(bad).transit(any(), any());
        assertThat(chat.getState()).isEqualTo(ChatState.EXERCISE_REVIEW);
    }

    @Test
    void compositeShouldKeepFallbackForUnknownReviewPayload() {
        var approve = mock(ApproveCbExerciseReviewTransition.class);
        var remark = mock(RemarkCbExerciseReviewTransition.class);
        var good = mock(RateCbExerciseReviewTransition.class);
        var bad = mock(RateCbExerciseReviewTransition.class);
        var transition = new ExerciseReviewCbExerciseReviewTransition(approve, remark, good, bad);
        var chat = reviewChat();
        var contextBefore = chat.contextView();

        var result = transition.transit(chat, Action.callback("exreview:bogus", 1));

        assertThat(result).isEqualTo(new ActionResult.TextResponse(Messages.USE_BUTTONS_BELOW));
        assertThat(chat.getState()).isEqualTo(ChatState.EXERCISE_REVIEW);
        assertThat(chat.contextView()).isEqualTo(contextBefore);
        verifyNoInteractions(approve, remark, good, bad);
    }

    @Test
    void approveAndRemarkShouldStillWorkAfterRatingWithSameChatInstance() {
        var approve = mock(ApproveCbExerciseReviewTransition.class);
        var remark = mock(RemarkCbExerciseReviewTransition.class);
        when(approve.transit(any(), any())).thenReturn(new ActionResult.TextResponse("approve"));
        when(remark.transit(any(), any())).thenReturn(new ActionResult.TextResponse("remark"));
        var rateExercise = mock(RateExercise.class);
        when(rateExercise.execute(any())).thenAnswer(invocation -> new RateExerciseResult(FeedbackRating.GOOD,
                ExerciseType.FILL_IN_THE_BLANK, true));
        var findTeacher = mock(com.hydroyura.eta.teacher.api.teacher.FindTeacher.class);
        when(findTeacher.findByTelegramChatId(1L)).thenReturn(Optional.of(
                com.hydroyura.eta.teacher.api.teacher.TeacherId.generate()));
        var resolver = new ChatTeacherResolver(findTeacher);
        var transition = new ExerciseReviewCbExerciseReviewTransition(approve, remark,
                new RateCbExerciseReviewTransition(FeedbackRating.GOOD, rateExercise, resolver,
                        Messages.EXERCISE_FEEDBACK_SAVED_GOOD),
                new RateCbExerciseReviewTransition(FeedbackRating.BAD, rateExercise, resolver,
                        Messages.EXERCISE_FEEDBACK_SAVED_BAD));
        var chat = reviewChat();
        var contextBefore = chat.contextView();

        var rated = transition.transit(chat, Action.callback("exreview:good", 1));
        var approved = transition.transit(chat, Action.callback("exreview:approve", 1));
        var remarked = transition.transit(chat, Action.callback("exreview:remark", 1));

        assertThat(rated).isEqualTo(new ActionResult.TextResponse(Messages.EXERCISE_FEEDBACK_SAVED_GOOD));
        assertThat(((ActionResult.TextResponse) approved).text()).isEqualTo("approve");
        assertThat(((ActionResult.TextResponse) remarked).text()).isEqualTo("remark");
        assertThat(chat.contextView()).isEqualTo(contextBefore);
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
                allowingSupport(), optionsSupport(false), topicAccess(), AccessTestFixtures.resolver());

        var result = transition.transit(chat, new Action.Input("сделай про путешествия"));

        assertThat(chat.getState()).isEqualTo(ChatState.EXERCISE_REVIEW);
        assertThat(result).isInstanceOf(ActionResult.TextMessages.class);

        var captor = ArgumentCaptor.forClass(GenerateExerciseCommand.class);
        verify(generate).execute(captor.capture());
        assertThat(captor.getValue().remark()).isEqualTo("сделай про путешествия");
        assertThat(captor.getValue().itemCount()).isNull();
    }

    @Test
    void remarkInputForReviewExerciseShouldPassTwiceDueWordsAsItemCount() {
        var generate = mock(GenerateExercise.class);
        var support = mock(ExerciseWordSelectionSupport.class);
        var findExercise = mock(FindExercise.class);
        var properties = new ChatbotExerciseGenerationProperties();
        var wordA = com.hydroyura.eta.dictionary.api.word.WordInfoId.generate();
        var wordB = com.hydroyura.eta.dictionary.api.word.WordInfoId.generate();
        when(support.dictionaryId(any())).thenReturn(DictionaryId.generate());
        when(support.cefrLevel(any())).thenReturn(CefrLevel.B1);
        when(support.selectedWordIds(any())).thenReturn(Set.of(wordA));
        when(generate.execute(any())).thenReturn(exercise(ReviewTopic.INSTANCE));

        var chat = reviewChat();
        chat.put(EXERCISE_TOPIC, ReviewTopic.INSTANCE);
        chat.putStringSet(WORD_SELECTION, Set.of(wordA.value().toString()));
        var transition = new InputAwaitingExerciseRemarkTransition(generate, support, findExercise, properties,
                allowingSupport(), optionsSupport(false), topicAccess(), AccessTestFixtures.resolver());

        var result = transition.transit(chat, new Action.Input("сделай проще"));

        assertThat(chat.getState()).isEqualTo(ChatState.EXERCISE_REVIEW);
        assertThat(result).isInstanceOf(ActionResult.TextMessages.class);
        assertThat(((ActionResult.TextMessages) result).messages().getFirst().text())
                .contains("Тема: Повторение слов");
        var captor = ArgumentCaptor.forClass(GenerateExerciseCommand.class);
        verify(generate).execute(captor.capture());
        assertThat(captor.getValue().topic()).isEqualTo(ReviewTopic.INSTANCE);
        assertThat(captor.getValue().itemCount()).isEqualTo(2);

        // два due-слова → itemCount = 4
        var generateTwo = mock(GenerateExercise.class);
        when(support.selectedWordIds(any())).thenReturn(Set.of(wordA, wordB));
        when(generateTwo.execute(any())).thenReturn(exercise(ReviewTopic.INSTANCE));
        var chatTwo = reviewChat();
        chatTwo.put(EXERCISE_TOPIC, ReviewTopic.INSTANCE);
        chatTwo.putStringSet(WORD_SELECTION,
                Set.of(wordA.value().toString(), wordB.value().toString()));
        new InputAwaitingExerciseRemarkTransition(generateTwo, support, findExercise, properties,
                allowingSupport(), optionsSupport(false), topicAccess(), AccessTestFixtures.resolver())
                .transit(chatTwo, new Action.Input("сделай проще"));
        var captorTwo = ArgumentCaptor.forClass(GenerateExerciseCommand.class);
        verify(generateTwo).execute(captorTwo.capture());
        assertThat(captorTwo.getValue().itemCount()).isEqualTo(4);
    }

    @Test
    void remarkInputForCustomTopicShouldKeepItemCountNull() {
        var generate = mock(GenerateExercise.class);
        var support = mock(ExerciseWordSelectionSupport.class);
        var findExercise = mock(FindExercise.class);
        var properties = new ChatbotExerciseGenerationProperties();
        when(support.dictionaryId(any())).thenReturn(DictionaryId.generate());
        when(support.cefrLevel(any())).thenReturn(CefrLevel.B1);
        when(support.selectedWordIds(any())).thenReturn(Set.of(
                com.hydroyura.eta.dictionary.api.word.WordInfoId.generate()));
        when(generate.execute(any())).thenReturn(exercise(new CustomTopic("Past Simple")));

        var chat = reviewChat();
        chat.put(EXERCISE_TOPIC, new CustomTopic("Past Simple"));
        var transition = new InputAwaitingExerciseRemarkTransition(generate, support, findExercise, properties,
                allowingSupport(), optionsSupport(false), topicAccess(), AccessTestFixtures.resolver());

        transition.transit(chat, new Action.Input("сделай проще"));

        var captor = ArgumentCaptor.forClass(GenerateExerciseCommand.class);
        verify(generate).execute(captor.capture());
        assertThat(captor.getValue().itemCount()).isNull();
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
                allowingSupport(), optionsSupport(false), topicAccess(), AccessTestFixtures.resolver());

        var result = transition.transit(chat, new Action.Input("сделай про путешествия"));

        assertThat(chat.getState()).isEqualTo(ChatState.EXERCISE_REVIEW);
        assertThat(chat.get(EXERCISE_ID, ExerciseId.class)).isEqualTo(previousId);
        assertThat(result).isInstanceOf(ActionResult.TextMessages.class);
        assertThat(((ActionResult.TextMessages) result).messages().get(0).text()).contains("ошибка генерации");
    }

    @Test
    void remarkInputWithoutPreviousReviewShouldRenderStartLessonLabel() {
        var generate = mock(GenerateExercise.class);
        var support = mock(ExerciseWordSelectionSupport.class);
        var findExercise = mock(FindExercise.class);
        var properties = new ChatbotExerciseGenerationProperties();
        properties.setErrorMessage("ошибка генерации");
        when(support.dictionaryId(any())).thenReturn(DictionaryId.generate());
        when(support.cefrLevel(any())).thenReturn(CefrLevel.B1);
        when(support.selectedWordIds(any())).thenReturn(Set.of());
        when(generate.execute(any())).thenThrow(new ExerciseGenerationException("AI down"));
        when(findExercise.findById(any())).thenReturn(Optional.empty());
        var chat = reviewChat();

        var transition = new InputAwaitingExerciseRemarkTransition(generate, support, findExercise, properties,
                allowingSupport(), optionsSupport(false), topicAccess(), AccessTestFixtures.resolver());

        var result = transition.transit(chat, new Action.Input("сделай про путешествия"));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithInlineKeyboard.class,
                inline -> assertThat(inline.text()).isEqualTo("ошибка генерации"));
        assertThat(StudentOptionsTestFixture.lessonButtonLabel(result)).isEqualTo(Buttons.START_LESSON);
        assertThat(chat.contextView()).containsOnlyKeys(SELECTED_STUDENT_ID.getValue(),
                SELECTED_STUDENT_NAME.getValue());
    }

    @Test
    void remarkInputWithoutPreviousReviewShouldRenderContinueLessonLabelWhenStudentHasActiveLesson() {
        var generate = mock(GenerateExercise.class);
        var support = mock(ExerciseWordSelectionSupport.class);
        var findExercise = mock(FindExercise.class);
        var properties = new ChatbotExerciseGenerationProperties();
        properties.setErrorMessage("ошибка генерации");
        when(support.dictionaryId(any())).thenReturn(DictionaryId.generate());
        when(support.cefrLevel(any())).thenReturn(CefrLevel.B1);
        when(support.selectedWordIds(any())).thenReturn(Set.of());
        when(generate.execute(any())).thenThrow(new ExerciseGenerationException("AI down"));
        when(findExercise.findById(any())).thenReturn(Optional.empty());
        var chat = reviewChat();

        var transition = new InputAwaitingExerciseRemarkTransition(generate, support, findExercise, properties,
                allowingSupport(), optionsSupport(true), topicAccess(), AccessTestFixtures.resolver());

        var result = transition.transit(chat, new Action.Input("сделай про путешествия"));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(StudentOptionsTestFixture.lessonButtonLabel(result)).isEqualTo(Buttons.CONTINUE_LESSON);
        assertThat(chat.contextView()).containsOnlyKeys(SELECTED_STUDENT_ID.getValue(),
                SELECTED_STUDENT_NAME.getValue());
    }

    @ParameterizedTest
    @ValueSource(strings = {"wh-questions",
            "tenses-and-aspects",
            "no-such-topic"})
    void remarkInputShouldShowTopicUnavailableBeforeRateLimitWhenSavedTopicIsHiddenSectionOrUnknown(String slug) {
        var generate = mock(GenerateExercise.class);
        var findExercise = mock(FindExercise.class);
        var rateLimit = mock(LlmRateLimitSupport.class);
        var properties = new ChatbotExerciseGenerationProperties();
        properties.setErrorMessage("ошибка генерации");
        var chat = reviewChat();
        chat.put(EXERCISE_TOPIC, new CatalogTopic(slug));

        var transition = new InputAwaitingExerciseRemarkTransition(generate, mock(ExerciseWordSelectionSupport.class),
                findExercise, properties, rateLimit, optionsSupport(false), topicAccess(), AccessTestFixtures
                        .resolver());

        var result = transition.transit(chat, new Action.Input("сделай про путешествия"));

        assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithInlineKeyboard.class,
                inline -> assertThat(inline.text()).isEqualTo(Messages.TOPIC_UNAVAILABLE));
        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(chat.contextView()).doesNotContainKeys(EXERCISE_TOPIC.getValue(), EXERCISE_ID.getValue());
        verifyNoInteractions(rateLimit, generate);
    }

    @Test
    void remarkInputShouldShowTopicUnavailableInsteadOfErrorMessageWhenUseCaseRejectsTopic() {
        var generate = mock(GenerateExercise.class);
        var support = mock(ExerciseWordSelectionSupport.class);
        var findExercise = mock(FindExercise.class);
        var properties = new ChatbotExerciseGenerationProperties();
        properties.setErrorMessage("ошибка генерации");
        when(support.dictionaryId(any())).thenReturn(DictionaryId.generate());
        when(support.cefrLevel(any())).thenReturn(CefrLevel.B1);
        when(support.selectedWordIds(any())).thenReturn(Set.of());
        when(generate.execute(any())).thenThrow(new TopicUnavailableException("present-simple"));
        var chat = reviewChat();

        var transition = new InputAwaitingExerciseRemarkTransition(generate, support, findExercise, properties,
                allowingSupport(), optionsSupport(false), topicAccess(), AccessTestFixtures.resolver());

        var result = transition.transit(chat, new Action.Input("сделай про путешествия"));

        assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithInlineKeyboard.class,
                inline -> assertThat(inline.text()).isEqualTo(Messages.TOPIC_UNAVAILABLE));
        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(chat.contextView()).doesNotContainKeys(EXERCISE_TOPIC.getValue(), EXERCISE_ID.getValue());
    }

    @Test
    void remarkInputShouldShowPremiumRequiredBeforeRateLimitWhenTopicIsPaidAndPlanIsFree() {
        var generate = mock(GenerateExercise.class);
        var rateLimit = mock(LlmRateLimitSupport.class);
        var chat = reviewChat();
        chat.put(EXERCISE_TOPIC, new CatalogTopic("present-continuous"));
        var transition = new InputAwaitingExerciseRemarkTransition(generate, mock(ExerciseWordSelectionSupport.class),
                mock(FindExercise.class), new ChatbotExerciseGenerationProperties(), rateLimit, optionsSupport(false),
                topicAccess(SubscriptionPlan.FREE), AccessTestFixtures.resolver());

        var result = transition.transit(chat, new Action.Input("сделай про путешествия"));

        assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithInlineKeyboard.class,
                inline -> assertThat(inline.text()).isEqualTo(Messages.PREMIUM_REQUIRED));
        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(chat.contextView()).doesNotContainKeys(EXERCISE_TOPIC.getValue(), EXERCISE_ID.getValue());
        verifyNoInteractions(rateLimit, generate);
    }

    @Test
    void remarkInputShouldShowPremiumRequiredInsteadOfErrorMessageWhenUseCaseDeniesAccess() {
        var generate = mock(GenerateExercise.class);
        var support = mock(ExerciseWordSelectionSupport.class);
        var properties = new ChatbotExerciseGenerationProperties();
        properties.setErrorMessage("ошибка генерации");
        when(support.dictionaryId(any())).thenReturn(DictionaryId.generate());
        when(support.cefrLevel(any())).thenReturn(CefrLevel.B1);
        when(support.selectedWordIds(any())).thenReturn(Set.of());
        when(generate.execute(any()))
                .thenThrow(new TopicAccessDeniedException("present-continuous", AccessTier.PREMIUM));
        var chat = reviewChat();
        var transition = new InputAwaitingExerciseRemarkTransition(generate, support, mock(FindExercise.class),
                properties, allowingSupport(), optionsSupport(false), topicAccess(),
                AccessTestFixtures.resolver());

        var result = transition.transit(chat, new Action.Input("сделай про путешествия"));

        assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithInlineKeyboard.class,
                inline -> assertThat(inline.text()).isEqualTo(Messages.PREMIUM_REQUIRED));
        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(chat.contextView()).doesNotContainKeys(EXERCISE_TOPIC.getValue(), EXERCISE_ID.getValue());
    }

    @Test
    void remarkInputShouldCheckAccessThenQuotaThenGenerateWithTeacherInCommand() {
        var generate = mock(GenerateExercise.class);
        var support = mock(ExerciseWordSelectionSupport.class);
        var rateLimit = allowingSupport();
        var access = mock(TopicAccess.class);
        when(support.dictionaryId(any())).thenReturn(DictionaryId.generate());
        when(support.cefrLevel(any())).thenReturn(CefrLevel.B1);
        when(support.selectedWordIds(any())).thenReturn(Set.of());
        when(generate.execute(any())).thenReturn(exercise());
        var chat = reviewChat();
        var transition = new InputAwaitingExerciseRemarkTransition(generate, support, mock(FindExercise.class),
                new ChatbotExerciseGenerationProperties(), rateLimit, optionsSupport(false), access,
                AccessTestFixtures.resolver());

        transition.transit(chat, new Action.Input("сделай про путешествия"));

        var inOrder = org.mockito.Mockito.inOrder(access, rateLimit, generate);
        inOrder.verify(access).requireAccess(AccessTestFixtures.TEACHER_ID, new CatalogTopic("present-simple"));
        inOrder.verify(rateLimit).allowed(any(), any());
        var captor = ArgumentCaptor.forClass(GenerateExerciseCommand.class);
        inOrder.verify(generate).execute(captor.capture());
        assertThat(captor.getValue().teacherId()).isEqualTo(AccessTestFixtures.TEACHER_ID);
    }

    @Test
    void approveShouldPublishTwoPdfsAndLinkForMatchingExercise() {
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
        var pool = List.of("яблоко", "кот");
        var matching = new ExerciseDto(previousId, ExerciseType.MATCHING, NoTopic.INSTANCE, null, "content",
                List.of("яблоко", "кот"), List.of(new ExerciseItem("apple", pool, "яблоко"),
                        new ExerciseItem("cat", pool, "кот")), ExerciseStatus.GENERATED);
        when(findExercise.findById(previousId)).thenReturn(Optional.of(matching));
        when(generateExercisePdf.execute(any())).thenReturn(new ExercisePdfBundle(
                new ExercisePdfDocument("exercise.pdf", new byte[]{1}),
                new ExercisePdfDocument("answers.pdf", new byte[]{2})));

        var result = new ApproveCbExerciseReviewTransition(publish, support, findExercise, generateExercisePdf,
                optionsSupport(false)).transit(chat, Action.callback("exreview:approve", 1));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(result).isInstanceOf(ActionResult.SendDocuments.class);
        assertThat(((ActionResult.SendDocuments) result).documents()).hasSize(2);
        assertThat(((ActionResult.SendDocuments) result).text()).contains("http://localhost:8080/exercises/tok");
    }

    @Test
    void remarkInputForOpenClozeShouldRegenerateSameTypeAndShowItsLabel() {
        var generate = mock(GenerateExercise.class);
        var support = mock(ExerciseWordSelectionSupport.class);
        var findExercise = mock(FindExercise.class);
        var properties = new ChatbotExerciseGenerationProperties();
        when(support.dictionaryId(any())).thenReturn(DictionaryId.generate());
        when(support.cefrLevel(any())).thenReturn(CefrLevel.B1);
        when(support.selectedWordIds(any())).thenReturn(Set.of());
        var regenerated = new ExerciseDto(ExerciseId.generate(), ExerciseType.OPEN_CLOZE,
                new CatalogTopic("present-simple"), null, "content", List.of("walks"),
                List.of(new ExerciseItem("She ___ to school every morning.", List.of(), "walks")),
                ExerciseStatus.GENERATED);
        when(generate.execute(any())).thenReturn(regenerated);
        var chat = reviewChat();
        chat.put(EXERCISE_TYPE, ExerciseType.OPEN_CLOZE);

        var result = new InputAwaitingExerciseRemarkTransition(generate, support, findExercise, properties,
                allowingSupport(), optionsSupport(false), topicAccess(), AccessTestFixtures.resolver())
                .transit(chat, new Action.Input("сделай сложнее"));

        assertThat(chat.getState()).isEqualTo(ChatState.EXERCISE_REVIEW);
        assertThat(((ActionResult.TextMessages) result).messages().getFirst().text())
                .contains("✏️ Open cloze")
                .doesNotContain("🔤 Multiple choice");
        var captor = ArgumentCaptor.forClass(GenerateExerciseCommand.class);
        verify(generate).execute(captor.capture());
        assertThat(captor.getValue().type()).isEqualTo(ExerciseType.OPEN_CLOZE);
        assertThat(captor.getValue().remark()).isEqualTo("сделай сложнее");
    }

    @Test
    void remarkInputForSentenceTransformationShouldRegenerateSameTypeAndShowItsLabel() {
        var generate = mock(GenerateExercise.class);
        var support = mock(ExerciseWordSelectionSupport.class);
        var findExercise = mock(FindExercise.class);
        var properties = new ChatbotExerciseGenerationProperties();
        when(support.dictionaryId(any())).thenReturn(DictionaryId.generate());
        when(support.cefrLevel(any())).thenReturn(CefrLevel.B1);
        when(support.selectedWordIds(any())).thenReturn(Set.of());
        var regenerated = new ExerciseDto(ExerciseId.generate(), ExerciseType.SENTENCE_TRANSFORMATION,
                new CatalogTopic("present-simple"), null, "content", List.of("She does not like tea."),
                List.of(new ExerciseItem("Rewrite as a negative statement: She likes tea.", List.of(),
                        "She does not like tea.")), ExerciseStatus.GENERATED);
        when(generate.execute(any())).thenReturn(regenerated);
        var chat = reviewChat();
        chat.put(EXERCISE_TYPE, ExerciseType.SENTENCE_TRANSFORMATION);

        var result = new InputAwaitingExerciseRemarkTransition(generate, support, findExercise, properties,
                allowingSupport(), optionsSupport(false), topicAccess(), AccessTestFixtures.resolver())
                .transit(chat, new Action.Input("другие пункты"));

        assertThat(chat.getState()).isEqualTo(ChatState.EXERCISE_REVIEW);
        assertThat(((ActionResult.TextMessages) result).messages().getFirst().text())
                .contains("✏️ Sentence transformation");
        var captor = ArgumentCaptor.forClass(GenerateExerciseCommand.class);
        verify(generate).execute(captor.capture());
        assertThat(captor.getValue().type()).isEqualTo(ExerciseType.SENTENCE_TRANSFORMATION);
    }

    private static TopicAccess topicAccess() {
        return topicAccess(SubscriptionPlan.PREMIUM);
    }

    private static TopicAccess topicAccess(SubscriptionPlan plan) {
        return AccessTestFixtures.access(plan, TopicsHolder.CATALOG);
    }

    private static final class TopicsHolder {

        private static final GrammarTopicCatalog CATALOG =
                new GrammarTopicCatalog("/exercise/topics/grammar-topics.json");
    }

    private static StudentOptionsSupport optionsSupport(boolean hasActiveLesson) {
        var builder = StudentOptionsTestFixture.chat(1L).student(STUDENT_ID, "Anna");
        if (hasActiveLesson) {
            builder.activeLesson(STUDENT_ID, LessonId.generate());
        }
        return builder.build();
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
        when(support.allowed(any(), any())).thenReturn(true);
        return support;
    }

    private static ExerciseDto exercise(com.hydroyura.eta.exercise.api.exercise.ExerciseTopic topic) {
        return new ExerciseDto(ExerciseId.generate(), ExerciseType.FILL_IN_THE_BLANK, topic, null, "content",
                List.of("go"), List.of(new ExerciseItem("I ___ to school.", List.of(), "go")),
                ExerciseStatus.GENERATED);
    }

    private ExerciseDto exercise() {
        return new ExerciseDto(ExerciseId.generate(), ExerciseType.FILL_IN_THE_BLANK, new CustomTopic("Animals"), null,
                "content", List.of("eat"), List.of(new ExerciseItem("I ___ an apple.", List.of(), "eat")),
                ExerciseStatus.GENERATED);
    }
}
