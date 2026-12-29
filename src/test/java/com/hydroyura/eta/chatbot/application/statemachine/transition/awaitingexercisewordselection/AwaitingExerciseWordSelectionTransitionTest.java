package com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisewordselection;

import com.hydroyura.eta.chatbot.application.config.properties.ChatbotExerciseGenerationProperties;
import com.hydroyura.eta.chatbot.application.config.properties.ChatbotPaginationProperties;
import com.hydroyura.eta.chatbot.application.ratelimit.LlmRateGroup;
import com.hydroyura.eta.chatbot.application.statemachine.transition.LlmRateLimitSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.StudentOptionsSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.StudentOptionsTestFixture;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.api.dictionary.FindWords;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.dictionary.api.word.WordProjection;
import com.hydroyura.eta.dictionary.api.word.WordStatus;
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.CustomTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseDto;
import com.hydroyura.eta.exercise.api.exercise.ExerciseGenerationException;
import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseItem;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.exercise.GenerateExercise;
import com.hydroyura.eta.exercise.api.exercise.GenerateExerciseCommand;
import com.hydroyura.eta.exercise.api.exercise.InsufficientMatchingPairsException;
import com.hydroyura.eta.exercise.api.exercise.NoTopic;
import com.hydroyura.eta.exercise.api.exercise.AccessTier;
import com.hydroyura.eta.exercise.api.exercise.TopicAccess;
import com.hydroyura.eta.exercise.api.exercise.TopicAccessDeniedException;
import com.hydroyura.eta.chatbot.application.statemachine.transition.AccessTestFixtures;
import com.hydroyura.eta.teacher.api.teacher.SubscriptionPlan;
import com.hydroyura.eta.exercise.api.exercise.TopicUnavailableException;
import com.hydroyura.eta.exercise.application.topic.GrammarTopicCatalog;
import com.hydroyura.eta.exercise.domain.exercise.ExerciseStatus;
import com.hydroyura.eta.exercise.ExerciseLlmFixtures;
import com.hydroyura.eta.exercise.application.port.ExerciseLlmClient;
import com.hydroyura.eta.exercise.application.port.LlmCompletion;
import com.hydroyura.eta.exercise.application.usecase.GenerateExerciseUseCase;
import com.hydroyura.eta.exercise.application.usecase.PersistGeneratedExercise;
import com.hydroyura.eta.exercise.domain.exercise.ExerciseRepository;
import com.hydroyura.eta.student.api.lesson.LessonId;
import com.hydroyura.eta.student.api.student.CefrLevel;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.api.student.StudentQuery;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_TOPIC;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_THEMATIC_TOPIC;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_TYPE;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_NAME;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTION_PAGE;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_FILTER;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_SELECTION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AwaitingExerciseWordSelectionTransitionTest {

    private StudentQuery studentQuery;

    private FindWords findWords;

    private ExerciseWordSelectionSupport support;

    private StudentId studentId;

    private DictionaryId dictionaryId;

    private StudentOptionsSupport optionsSupport;

    @BeforeEach
    void setUp() {
        studentQuery = mock(StudentQuery.class);
        findWords = mock(FindWords.class);
        support = new ExerciseWordSelectionSupport(studentQuery, findWords, new ChatbotPaginationProperties());

        studentId = StudentId.generate();
        dictionaryId = DictionaryId.generate();
        when(studentQuery.getDictionaryId(studentId)).thenReturn(Optional.of(dictionaryId));
        optionsSupport = StudentOptionsTestFixture.chat(1L).student(studentId, "Anna").build();
    }

    @Test
    void shouldToggleWordSelection() {
        var appleId = WordInfoId.generate();
        when(findWords.findByDictionaryId(dictionaryId)).thenReturn(Set.of(
                new WordProjection(appleId, "apple", List.of("яблоко"), PartOfSpeech.NOUN, WordStatus.NEW)));

        var transition = new WordToggleCbAwaitingExerciseWordSelectionTransition(support);
        var chat = chatWithSelection(Set.of(appleId.value().toString()));

        transition.transit(chat, Action.callback("exword" + ":" + appleId.value().toString(), 1));
        assertThat(chat.getStringSet(WORD_SELECTION)).isEqualTo(Set.of());

        transition.transit(chat, Action.callback("exword" + ":" + appleId.value().toString(), 1));
        assertThat(chat.getStringSet(WORD_SELECTION)).isEqualTo(Set.of(appleId.value().toString()));
    }

    @Test
    void shouldChangeFilterAndResetPage() {
        var appleId = WordInfoId.generate();
        when(findWords.findByDictionaryId(dictionaryId)).thenReturn(Set.of(
                new WordProjection(appleId, "apple", List.of("яблоко"), PartOfSpeech.NOUN, WordStatus.NEW)));

        var transition = new FilterCbAwaitingExerciseWordSelectionTransition(support);
        var chat = chatWithSelection(Set.of(appleId.value().toString()));
        chat.put(SELECTION_PAGE, 1);

        transition.transit(chat, Action.callback("exfilter" + ":" + "new", 1));

        assertThat(chat.get(WORD_FILTER, String.class)).isEqualTo("NEW");
        assertThat(chat.get(SELECTION_PAGE, Integer.class)).isEqualTo(0);
        assertThat(chat.getStringSet(WORD_SELECTION)).isEqualTo(Set.of(appleId.value().toString()));
    }

    @Test
    void shouldChangePage() {
        var words = IntStream.range(0, 10)
                .mapToObj(i -> new WordProjection(WordInfoId.generate(), "word" + i, List.of("перевод"),
                        PartOfSpeech.NOUN, WordStatus.IN_PROGRESS))
                .collect(Collectors.toSet());
        when(findWords.findByDictionaryId(dictionaryId)).thenReturn(words);

        var transition = new PageCbAwaitingExerciseWordSelectionTransition(support);
        var chat = chatWithSelection(Set.of());
        chat.put(WORD_FILTER, "ALL");

        var next = transition.transit(chat, Action.callback("expg" + ":" + "next", 1));
        assertThat(chat.get(SELECTION_PAGE, Integer.class)).isEqualTo(1);
        assertThat(((ActionResult.EditMessageText) next).text()).endsWith("Страница 2/2");
        assertThat(paginationTexts(next)).containsExactly(Buttons.PREV);

        var prev = transition.transit(chat, Action.callback("expg" + ":" + "prev", 1));
        assertThat(chat.get(SELECTION_PAGE, Integer.class)).isEqualTo(0);
        assertThat(((ActionResult.EditMessageText) prev).text()).endsWith("Страница 1/2");
        assertThat(paginationTexts(prev)).containsExactly(Buttons.NEXT);
    }

    @Test
    void shouldClampOutOfRangePageInIndicator() {
        var words = IntStream.range(0, 10)
                .mapToObj(i -> new WordProjection(WordInfoId.generate(), "word" + i, List.of("перевод"),
                        PartOfSpeech.NOUN, WordStatus.IN_PROGRESS))
                .collect(Collectors.toSet());
        when(findWords.findByDictionaryId(dictionaryId)).thenReturn(words);
        var chat = chatWithSelection(Set.of());
        chat.put(SELECTION_PAGE, 5);

        var result = support.render(chat, 1);

        assertThat(((ActionResult.EditMessageText) result).text()).endsWith("Страница 2/2");
    }

    private static List<String> paginationTexts(ActionResult result) {
        return ((ActionResult.EditMessageText) result).keyboard().stream()
                .flatMap(List::stream)
                .filter(button -> button.callbackData().startsWith("expg:"))
                .map(ActionResult.InlineButton::text)
                .toList();
    }

    @Test
    void shouldWarnWhenDoneWithNoSelection() {
        var generateExercise = mock(GenerateExercise.class);

        var transition = new GenerateCbAwaitingExerciseWordSelectionTransition(true, support, generateExercise,
                new ChatbotExerciseGenerationProperties(), allowingSupport(), optionsSupport, topicAccess(),
                AccessTestFixtures.resolver());
        var chat = chatWithSelection(Set.of());
        chat.put(EXERCISE_TYPE, ExerciseType.FILL_IN_THE_BLANK);

        var result = transition.transit(chat, Action.callback("exdone", 1));

        assertThat(result).isInstanceOf(ActionResult.EditMessageText.class);
        assertThat(((ActionResult.EditMessageText) result).text()).contains("не выбрали ни одного слова");
        verifyNoInteractions(generateExercise);
    }

    @Test
    void shouldGenerateWithSelectedWordsAndEnterReview() {
        var generateExercise = mock(GenerateExercise.class);

        var appleId = WordInfoId.generate();
        when(studentQuery.getCefrLevel(studentId)).thenReturn(Optional.of(CefrLevel.B1));
        when(findWords.findByDictionaryIdAndWordIds(dictionaryId, Set.of(appleId))).thenReturn(Set.of(
                new WordProjection(appleId, "apple", List.of("яблоко"), PartOfSpeech.NOUN, WordStatus.NEW)));
        var generated = exercise();
        when(generateExercise.execute(any())).thenReturn(generated);

        var transition = new GenerateCbAwaitingExerciseWordSelectionTransition(true, support, generateExercise,
                new ChatbotExerciseGenerationProperties(), allowingSupport(), optionsSupport, topicAccess(),
                AccessTestFixtures.resolver());
        var chat = chatWithSelection(Set.of(appleId.value().toString()));
        chat.put(EXERCISE_TYPE, ExerciseType.FILL_IN_THE_BLANK);
        chat.put(EXERCISE_TOPIC, new CatalogTopic("present-simple"));
        chat.put(EXERCISE_THEMATIC_TOPIC, "Travel");

        var result = transition.transit(chat, Action.callback("exdone", 1));

        assertThat(result).isInstanceOf(ActionResult.TextMessages.class);
        assertThat(chat.getState()).isEqualTo(ChatState.EXERCISE_REVIEW);
        assertThat(chat.get(EXERCISE_ID, ExerciseId.class)).isEqualTo(generated.id());
        assertThat(chat.contextView()).containsKeys(EXERCISE_TYPE.getValue(), EXERCISE_TOPIC.getValue(),
                EXERCISE_THEMATIC_TOPIC.getValue(), WORD_SELECTION.getValue());

        var captor = ArgumentCaptor.forClass(GenerateExerciseCommand.class);
        verify(generateExercise).execute(captor.capture());
        assertThat(captor.getValue().wordIds()).containsExactly(appleId);
        assertThat(captor.getValue().thematicTopic()).isEqualTo("Travel");
    }

    @Test
    void shouldGenerateWithoutWordsOnContinue() {
        var generateExercise = mock(GenerateExercise.class);

        when(studentQuery.getCefrLevel(studentId)).thenReturn(Optional.of(CefrLevel.B1));
        when(generateExercise.execute(any())).thenReturn(exercise());

        var transition = new GenerateCbAwaitingExerciseWordSelectionTransition(false, support, generateExercise,
                new ChatbotExerciseGenerationProperties(), allowingSupport(), optionsSupport, topicAccess(),
                AccessTestFixtures.resolver());
        var chat = chatWithSelection(Set.of());
        chat.put(EXERCISE_TYPE, ExerciseType.FILL_IN_THE_BLANK);
        chat.put(EXERCISE_TOPIC, new CatalogTopic("present-simple"));

        var result = transition.transit(chat, Action.callback("excont", 1));

        assertThat(result).isInstanceOf(ActionResult.TextMessages.class);
        assertThat(chat.getState()).isEqualTo(ChatState.EXERCISE_REVIEW);

        var captor = ArgumentCaptor.forClass(GenerateExerciseCommand.class);
        verify(generateExercise).execute(captor.capture());
        assertThat(captor.getValue().wordIds()).isEmpty();
    }

    @Test
    void shouldReturnToStudentOptionsOnSelectionBack() {
        var transition = new SelectionBackCbAwaitingExerciseWordSelectionTransition(optionsSupport);
        var chat = chatWithSelection(Set.of());
        chat.put(EXERCISE_TYPE, ExerciseType.FILL_IN_THE_BLANK);
        chat.put(EXERCISE_TOPIC, new CatalogTopic("present-simple"));
        chat.put(EXERCISE_THEMATIC_TOPIC, "Travel");

        var result = transition.transit(chat, Action.callback("exselback", 1));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(chat.contextView()).doesNotContainKeys(EXERCISE_TYPE.getValue(), EXERCISE_TOPIC.getValue(),
                EXERCISE_THEMATIC_TOPIC.getValue(), WORD_SELECTION.getValue(), WORD_FILTER.getValue(),
                SELECTION_PAGE.getValue());
        assertThat(result).isInstanceOf(ActionResult.EditMessageText.class);
        assertThat(StudentOptionsTestFixture.lessonButtonLabel(result)).isEqualTo(Buttons.START_LESSON);
    }

    @Test
    void shouldRenderContinueLessonLabelOnSelectionBackWhenStudentHasActiveLesson() {
        var activeOptions = StudentOptionsTestFixture.chat(1L)
                .student(studentId, "Anna")
                .activeLesson(studentId, LessonId.generate())
                .build();
        var transition = new SelectionBackCbAwaitingExerciseWordSelectionTransition(activeOptions);
        var chat = chatWithSelection(Set.of());

        var result = transition.transit(chat, Action.callback("exselback", 1));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(StudentOptionsTestFixture.lessonButtonLabel(result)).isEqualTo(Buttons.CONTINUE_LESSON);
        assertThat(StudentOptionsTestFixture.lessonButtonCallbackData(result)).isEqualTo("action:startlesson");
        assertThat(chat.contextView()).containsOnlyKeys(SELECTED_STUDENT_ID.getValue(),
                SELECTED_STUDENT_NAME.getValue());
    }

    @Test
    void shouldReturnErrorMessageAndResetFlowOnGenerationFailureWithWords() {
        var generateExercise = mock(GenerateExercise.class);
        var properties = new ChatbotExerciseGenerationProperties();
        properties.setErrorMessage("Генерация не удалась");

        var appleId = WordInfoId.generate();
        when(studentQuery.getCefrLevel(studentId)).thenReturn(Optional.of(CefrLevel.B1));
        when(generateExercise.execute(any())).thenThrow(new ExerciseGenerationException("AI down"));

        var transition = new GenerateCbAwaitingExerciseWordSelectionTransition(true, support, generateExercise,
                properties, allowingSupport(), optionsSupport, topicAccess(), AccessTestFixtures.resolver());
        var chat = chatWithSelection(Set.of(appleId.value().toString()));
        chat.put(EXERCISE_TYPE, ExerciseType.FILL_IN_THE_BLANK);
        chat.put(EXERCISE_TOPIC, new CatalogTopic("present-simple"));
        chat.put(EXERCISE_THEMATIC_TOPIC, "Travel");

        var result = transition.transit(chat, Action.callback("exdone", 1));

        assertThat(result).isInstanceOf(ActionResult.TextWithInlineKeyboard.class);
        assertThat(((ActionResult.TextWithInlineKeyboard) result).text()).isEqualTo("Генерация не удалась");
        assertThat(StudentOptionsTestFixture.lessonButtonLabel(result)).isEqualTo(Buttons.START_LESSON);
        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(chat.contextView()).doesNotContainKeys(EXERCISE_TYPE.getValue(), EXERCISE_TOPIC.getValue(),
                EXERCISE_THEMATIC_TOPIC.getValue(), WORD_SELECTION.getValue(), WORD_FILTER.getValue(),
                SELECTION_PAGE.getValue());
        assertThat(chat.contextView()).containsEntry(SELECTED_STUDENT_ID.getValue(), studentId.value().toString());
        assertThat(chat.contextView()).containsEntry(SELECTED_STUDENT_NAME.getValue(), "Anna");
    }

    @Test
    void shouldReturnErrorMessageAndResetFlowOnGenerationFailureWithoutWords() {
        var generateExercise = mock(GenerateExercise.class);
        var properties = new ChatbotExerciseGenerationProperties();
        properties.setErrorMessage("Генерация не удалась");

        when(studentQuery.getCefrLevel(studentId)).thenReturn(Optional.of(CefrLevel.B1));
        when(generateExercise.execute(any())).thenThrow(new ExerciseGenerationException("AI down"));

        var transition = new GenerateCbAwaitingExerciseWordSelectionTransition(false, support, generateExercise,
                properties, allowingSupport(), optionsSupport, topicAccess(), AccessTestFixtures.resolver());
        var chat = chatWithSelection(Set.of());
        chat.put(EXERCISE_TYPE, ExerciseType.FILL_IN_THE_BLANK);
        chat.put(EXERCISE_TOPIC, new CatalogTopic("present-simple"));

        var result = transition.transit(chat, Action.callback("excont", 1));

        assertThat(result).isInstanceOf(ActionResult.TextWithInlineKeyboard.class);
        assertThat(((ActionResult.TextWithInlineKeyboard) result).text()).isEqualTo("Генерация не удалась");
        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(chat.contextView()).doesNotContainKeys(EXERCISE_TYPE.getValue(), EXERCISE_TOPIC.getValue(),
                EXERCISE_THEMATIC_TOPIC.getValue(), WORD_SELECTION.getValue(), WORD_FILTER.getValue(),
                SELECTION_PAGE.getValue());
        assertThat(chat.contextView()).containsEntry(SELECTED_STUDENT_ID.getValue(), studentId.value().toString());
        assertThat(chat.contextView()).containsEntry(SELECTED_STUDENT_NAME.getValue(), "Anna");
    }

    @Test
    void shouldUseDefaultErrorMessageOnGenerationFailure() {
        var generateExercise = mock(GenerateExercise.class);
        var properties = new ChatbotExerciseGenerationProperties();

        when(studentQuery.getCefrLevel(studentId)).thenReturn(Optional.of(CefrLevel.B1));
        when(generateExercise.execute(any())).thenThrow(new ExerciseGenerationException("AI down"));

        var transition = new GenerateCbAwaitingExerciseWordSelectionTransition(false, support, generateExercise,
                properties, allowingSupport(), optionsSupport, topicAccess(), AccessTestFixtures.resolver());
        var chat = chatWithSelection(Set.of());
        chat.put(EXERCISE_TYPE, ExerciseType.FILL_IN_THE_BLANK);
        chat.put(EXERCISE_TOPIC, new CatalogTopic("present-simple"));

        var result = transition.transit(chat, Action.callback("excont", 1));

        assertThat(result).isInstanceOf(ActionResult.TextWithInlineKeyboard.class);
        assertThat(((ActionResult.TextWithInlineKeyboard) result).text())
                .isEqualTo("⚠️ Не удалось сгенерировать упражнение\n\nПопробуйте, пожалуйста, ещё раз немного позже.");
    }

    @Test
    void shouldRenderContinueLessonLabelOnGenerationErrorWhenStudentHasActiveLesson() {
        var generateExercise = mock(GenerateExercise.class);
        var properties = new ChatbotExerciseGenerationProperties();
        when(studentQuery.getCefrLevel(studentId)).thenReturn(Optional.of(CefrLevel.B1));
        when(generateExercise.execute(any())).thenThrow(new ExerciseGenerationException("AI down"));
        var activeOptions = StudentOptionsTestFixture.chat(1L)
                .student(studentId, "Anna")
                .activeLesson(studentId, LessonId.generate())
                .build();

        var transition = new GenerateCbAwaitingExerciseWordSelectionTransition(false, support, generateExercise,
                properties, allowingSupport(), activeOptions, topicAccess(), AccessTestFixtures.resolver());
        var chat = chatWithSelection(Set.of());
        chat.put(EXERCISE_TYPE, ExerciseType.FILL_IN_THE_BLANK);
        chat.put(EXERCISE_TOPIC, new CatalogTopic("present-simple"));

        var result = transition.transit(chat, Action.callback("excont", 1));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(StudentOptionsTestFixture.lessonButtonLabel(result)).isEqualTo(Buttons.CONTINUE_LESSON);
        assertThat(chat.contextView()).containsOnlyKeys(SELECTED_STUDENT_ID.getValue(),
                SELECTED_STUDENT_NAME.getValue());
    }

    @Test
    void shouldResetFlowAndSkipLlmWhenRateLimitExceeded() {
        var generateExercise = mock(GenerateExercise.class);
        var transition = new GenerateCbAwaitingExerciseWordSelectionTransition(true, support, generateExercise,
                new ChatbotExerciseGenerationProperties(), rejectingSupport(), optionsSupport, topicAccess(),
                AccessTestFixtures.resolver());
        var chat = chatWithSelection(Set.of(WordInfoId.generate().value().toString()));
        chat.put(EXERCISE_TYPE, ExerciseType.FILL_IN_THE_BLANK);
        chat.put(EXERCISE_TOPIC, new CatalogTopic("present-simple"));
        chat.put(EXERCISE_THEMATIC_TOPIC, "Travel");

        var result = transition.transit(chat, Action.callback("exdone", 1));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(chat.contextView()).doesNotContainKeys(EXERCISE_TYPE.getValue(), EXERCISE_TOPIC.getValue(),
                EXERCISE_THEMATIC_TOPIC.getValue(), WORD_SELECTION.getValue(), WORD_FILTER.getValue(),
                SELECTION_PAGE.getValue());
        assertThat(result).isInstanceOf(ActionResult.TextWithInlineKeyboard.class);
        assertThat(StudentOptionsTestFixture.lessonButtonLabel(result)).isEqualTo(Buttons.START_LESSON);
        verifyNoInteractions(generateExercise);
    }

    @Test
    void shouldRenderContinueLessonLabelOnRateLimitWhenStudentHasActiveLesson() {
        var generateExercise = mock(GenerateExercise.class);
        var activeOptions = StudentOptionsTestFixture.chat(1L)
                .student(studentId, "Anna")
                .activeLesson(studentId, LessonId.generate())
                .build();
        var transition = new GenerateCbAwaitingExerciseWordSelectionTransition(true, support, generateExercise,
                new ChatbotExerciseGenerationProperties(), rejectingSupport(), activeOptions, topicAccess(),
                AccessTestFixtures.resolver());
        var chat = chatWithSelection(Set.of(WordInfoId.generate().value().toString()));
        chat.put(EXERCISE_TYPE, ExerciseType.FILL_IN_THE_BLANK);
        chat.put(EXERCISE_TOPIC, new CatalogTopic("present-simple"));

        var result = transition.transit(chat, Action.callback("exdone", 1));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(StudentOptionsTestFixture.lessonButtonLabel(result)).isEqualTo(Buttons.CONTINUE_LESSON);
        assertThat(StudentOptionsTestFixture.lessonButtonCallbackData(result)).isEqualTo("action:startlesson");
        verifyNoInteractions(generateExercise);
    }

    @ParameterizedTest
    @ValueSource(strings = {"wh-questions",
            "tenses-and-aspects",
            "no-such-topic"})
    void shouldShowTopicUnavailableBeforeRateLimitWhenSavedTopicIsHiddenSectionOrUnknown(String slug) {
        var generateExercise = mock(GenerateExercise.class);
        var rateLimit = mock(LlmRateLimitSupport.class);
        var properties = new ChatbotExerciseGenerationProperties();
        properties.setErrorMessage("Генерация не удалась");
        var transition = new GenerateCbAwaitingExerciseWordSelectionTransition(true, support, generateExercise,
                properties, rateLimit, optionsSupport, topicAccess(), AccessTestFixtures.resolver());
        var chat = chatWithSelection(Set.of(WordInfoId.generate().value().toString()));
        chat.put(EXERCISE_TYPE, ExerciseType.FILL_IN_THE_BLANK);
        chat.put(EXERCISE_TOPIC, new CatalogTopic(slug));

        var result = transition.transit(chat, Action.callback("exdone", 1));

        assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithInlineKeyboard.class,
                inline -> assertThat(inline.text()).isEqualTo(Messages.TOPIC_UNAVAILABLE));
        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(chat.contextView()).doesNotContainKeys(EXERCISE_TYPE.getValue(), EXERCISE_TOPIC.getValue(),
                WORD_SELECTION.getValue());
        verifyNoInteractions(rateLimit, generateExercise);
    }

    @Test
    void shouldShowTopicUnavailableInsteadOfErrorMessageWhenUseCaseRejectsTopic() {
        var generateExercise = mock(GenerateExercise.class);
        var properties = new ChatbotExerciseGenerationProperties();
        properties.setErrorMessage("Генерация не удалась");
        when(studentQuery.getCefrLevel(studentId)).thenReturn(Optional.of(CefrLevel.B1));
        when(generateExercise.execute(any())).thenThrow(new TopicUnavailableException("present-simple"));
        var transition = new GenerateCbAwaitingExerciseWordSelectionTransition(true, support, generateExercise,
                properties, allowingSupport(), optionsSupport, topicAccess(), AccessTestFixtures.resolver());
        var chat = chatWithSelection(Set.of(WordInfoId.generate().value().toString()));
        chat.put(EXERCISE_TYPE, ExerciseType.FILL_IN_THE_BLANK);
        chat.put(EXERCISE_TOPIC, new CatalogTopic("present-simple"));

        var result = transition.transit(chat, Action.callback("exdone", 1));

        assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithInlineKeyboard.class,
                inline -> assertThat(inline.text()).isEqualTo(Messages.TOPIC_UNAVAILABLE));
        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(chat.contextView()).doesNotContainKeys(EXERCISE_TYPE.getValue(), EXERCISE_TOPIC.getValue());
    }

    @Test
    void shouldGenerateForCustomTopicWithoutCatalogCheck() {
        var generateExercise = mock(GenerateExercise.class);
        when(studentQuery.getCefrLevel(studentId)).thenReturn(Optional.of(CefrLevel.B1));
        when(generateExercise.execute(any())).thenReturn(exercise());
        var transition = new GenerateCbAwaitingExerciseWordSelectionTransition(true, support, generateExercise,
                new ChatbotExerciseGenerationProperties(), allowingSupport(), optionsSupport, topicAccess(),
                AccessTestFixtures.resolver());
        var chat = chatWithSelection(Set.of(WordInfoId.generate().value().toString()));
        chat.put(EXERCISE_TYPE, ExerciseType.FILL_IN_THE_BLANK);
        chat.put(EXERCISE_TOPIC, new CustomTopic("Gerunds after prepositions"));

        transition.transit(chat, Action.callback("exdone", 1));

        assertThat(chat.getState()).isEqualTo(ChatState.EXERCISE_REVIEW);
        verify(generateExercise).execute(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"present-continuous",
            "second-conditional"})
    void shouldShowPremiumRequiredBeforeRateLimitWhenSavedTopicIsPaidAndPlanIsFree(String slug) {
        var generateExercise = mock(GenerateExercise.class);
        var rateLimit = mock(LlmRateLimitSupport.class);
        var transition = new GenerateCbAwaitingExerciseWordSelectionTransition(true, support, generateExercise,
                new ChatbotExerciseGenerationProperties(), rateLimit, optionsSupport,
                topicAccess(SubscriptionPlan.FREE), AccessTestFixtures.resolver());
        var chat = chatWithSelection(Set.of(WordInfoId.generate().value().toString()));
        chat.put(EXERCISE_TYPE, ExerciseType.FILL_IN_THE_BLANK);
        chat.put(EXERCISE_TOPIC, new CatalogTopic(slug));

        var result = transition.transit(chat, Action.callback("exdone", 1));

        assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithInlineKeyboard.class,
                inline -> assertThat(inline.text()).isEqualTo(Messages.PREMIUM_REQUIRED));
        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(chat.contextView()).doesNotContainKeys(EXERCISE_TYPE.getValue(), EXERCISE_TOPIC.getValue(),
                WORD_SELECTION.getValue());
        verifyNoInteractions(rateLimit, generateExercise);
    }

    @Test
    void shouldShowPremiumRequiredWithoutRateLimitOnContinueBranchToo() {
        var generateExercise = mock(GenerateExercise.class);
        var rateLimit = mock(LlmRateLimitSupport.class);
        var transition = new GenerateCbAwaitingExerciseWordSelectionTransition(false, support, generateExercise,
                new ChatbotExerciseGenerationProperties(), rateLimit, optionsSupport,
                topicAccess(SubscriptionPlan.FREE), AccessTestFixtures.resolver());
        var chat = chatWithSelection(Set.of());
        chat.put(EXERCISE_TYPE, ExerciseType.FILL_IN_THE_BLANK);
        chat.put(EXERCISE_TOPIC, new CustomTopic("Gerunds after prepositions"));

        var result = transition.transit(chat, Action.callback("excont", 1));

        assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithInlineKeyboard.class,
                inline -> assertThat(inline.text()).isEqualTo(Messages.PREMIUM_REQUIRED));
        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        verifyNoInteractions(rateLimit, generateExercise);
    }

    @Test
    void shouldCheckAccessThenQuotaThenGenerateAndPassTeacherInCommand() {
        var generateExercise = mock(GenerateExercise.class);
        var rateLimit = allowingSupport();
        var access = mock(TopicAccess.class);
        when(studentQuery.getCefrLevel(studentId)).thenReturn(Optional.of(CefrLevel.B1));
        when(generateExercise.execute(any())).thenReturn(exercise());
        var transition = new GenerateCbAwaitingExerciseWordSelectionTransition(true, support, generateExercise,
                new ChatbotExerciseGenerationProperties(), rateLimit, optionsSupport, access,
                AccessTestFixtures.resolver());
        var chat = chatWithSelection(Set.of(WordInfoId.generate().value().toString()));
        chat.put(EXERCISE_TYPE, ExerciseType.FILL_IN_THE_BLANK);
        var topic = new CatalogTopic("present-continuous");
        chat.put(EXERCISE_TOPIC, topic);

        transition.transit(chat, Action.callback("exdone", 1));

        var inOrder = org.mockito.Mockito.inOrder(access, rateLimit, generateExercise);
        inOrder.verify(access).requireAccess(AccessTestFixtures.TEACHER_ID, topic);
        inOrder.verify(rateLimit).allowed(any(), any());
        var captor = ArgumentCaptor.forClass(GenerateExerciseCommand.class);
        inOrder.verify(generateExercise).execute(captor.capture());
        assertThat(captor.getValue().teacherId()).isEqualTo(AccessTestFixtures.TEACHER_ID);
    }

    @Test
    void shouldConsumeGenerateQuotaOnceEvenWhenLlmRetriesInternally() {
        // F-6: retry валидации делает 2 вызова LLM внутри use case, но квота GENERATE списывается
        // один раз (на уровне действия в transition'е, а не на вызов провайдера).
        var llm = mock(ExerciseLlmClient.class);
        var invalid = ExerciseLlmFixtures.gapFillJson("She ___ to work every day.", "goes",
                ExerciseLlmFixtures.DEFAULT_COUNT);
        var valid = ExerciseLlmFixtures.gapFillJson("I ___ (eat) an apple.", "eat",
                ExerciseLlmFixtures.DEFAULT_COUNT);
        when(llm.complete(any())).thenReturn(new LlmCompletion(invalid)).thenReturn(new LlmCompletion(valid));

        var generateExercise = new GenerateExerciseUseCase(ExerciseLlmFixtures.composer(llm, TopicsHolder.CATALOG),
                findWords, new PersistGeneratedExercise(mock(ExerciseRepository.class)), topicAccess());

        var appleId = WordInfoId.generate();
        when(studentQuery.getCefrLevel(studentId)).thenReturn(Optional.of(CefrLevel.B1));
        when(findWords.findByDictionaryIdAndWordIds(dictionaryId, Set.of(appleId))).thenReturn(Set.of(
                new WordProjection(appleId, "apple", List.of("яблоко"), PartOfSpeech.NOUN, WordStatus.NEW)));

        var rateLimit = allowingSupport();
        var transition = new GenerateCbAwaitingExerciseWordSelectionTransition(true, support, generateExercise,
                new ChatbotExerciseGenerationProperties(), rateLimit, optionsSupport, topicAccess(),
                AccessTestFixtures.resolver());
        var chat = chatWithSelection(Set.of(appleId.value().toString()));
        chat.put(EXERCISE_TYPE, ExerciseType.FILL_IN_THE_BLANK);
        chat.put(EXERCISE_TOPIC, new CatalogTopic("present-simple"));

        var result = transition.transit(chat, Action.callback("exdone", 1));

        assertThat(chat.getState()).isEqualTo(ChatState.EXERCISE_REVIEW);
        verify(llm, times(2)).complete(any());
        verify(rateLimit, times(1)).allowed(any(), any());
        assertThat(result).isInstanceOf(ActionResult.TextMessages.class);
    }

    @Test
    void shouldShowPremiumRequiredInsteadOfErrorMessageWhenUseCaseDeniesAccess() {
        var generateExercise = mock(GenerateExercise.class);
        var properties = new ChatbotExerciseGenerationProperties();
        properties.setErrorMessage("Генерация не удалась");
        when(studentQuery.getCefrLevel(studentId)).thenReturn(Optional.of(CefrLevel.B1));
        when(generateExercise.execute(any()))
                .thenThrow(new TopicAccessDeniedException("present-continuous", AccessTier.PREMIUM));
        var transition = new GenerateCbAwaitingExerciseWordSelectionTransition(true, support, generateExercise,
                properties, allowingSupport(), optionsSupport, topicAccess(), AccessTestFixtures.resolver());
        var chat = chatWithSelection(Set.of(WordInfoId.generate().value().toString()));
        chat.put(EXERCISE_TYPE, ExerciseType.FILL_IN_THE_BLANK);
        chat.put(EXERCISE_TOPIC, new CatalogTopic("present-continuous"));

        var result = transition.transit(chat, Action.callback("exdone", 1));

        assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithInlineKeyboard.class,
                inline -> assertThat(inline.text()).isEqualTo(Messages.PREMIUM_REQUIRED));
        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(chat.contextView()).doesNotContainKeys(EXERCISE_TYPE.getValue(), EXERCISE_TOPIC.getValue());
    }

    @Test
    void shouldKeepGenericErrorMessageForOtherGenerationFailures() {
        var generateExercise = mock(GenerateExercise.class);
        var properties = new ChatbotExerciseGenerationProperties();
        properties.setErrorMessage("Генерация не удалась");
        when(studentQuery.getCefrLevel(studentId)).thenReturn(Optional.of(CefrLevel.B1));
        when(generateExercise.execute(any())).thenThrow(new ExerciseGenerationException("AI down"));
        var transition = new GenerateCbAwaitingExerciseWordSelectionTransition(true, support, generateExercise,
                properties, allowingSupport(), optionsSupport, topicAccess(), AccessTestFixtures.resolver());
        var chat = chatWithSelection(Set.of(WordInfoId.generate().value().toString()));
        chat.put(EXERCISE_TYPE, ExerciseType.FILL_IN_THE_BLANK);
        chat.put(EXERCISE_TOPIC, new CatalogTopic("present-simple"));

        var result = transition.transit(chat, Action.callback("exdone", 1));

        assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithInlineKeyboard.class,
                inline -> assertThat(inline.text()).isEqualTo("Генерация не удалась"));
    }

    // ------------------------------------------------------------------ matching (issue #103)

    private Set<WordProjection> wordProjections(int count) {
        var words = new java.util.LinkedHashSet<WordProjection>();
        for (var i = 1; i <= count; i++) {
            words.add(new WordProjection(WordInfoId.generate(), "word" + i, List.of("перевод" + i),
                    PartOfSpeech.NOUN, WordStatus.IN_PROGRESS));
        }
        return words;
    }

    @Test
    void shouldGenerateMatchingWithoutCheckingQuotaAndEnterReview() {
        var generateExercise = mock(GenerateExercise.class);
        var rateLimit = rejectingSupport();
        var words = wordProjections(4);
        when(findWords.findByDictionaryId(dictionaryId)).thenReturn(words);
        when(studentQuery.getCefrLevel(studentId)).thenReturn(Optional.of(CefrLevel.B1));
        when(generateExercise.execute(any())).thenReturn(matchingExercise());
        var selection = words.stream().map(word -> word.id().value().toString())
                .collect(Collectors.toSet());
        var transition = new GenerateCbAwaitingExerciseWordSelectionTransition(true, support, generateExercise,
                new ChatbotExerciseGenerationProperties(), rateLimit, optionsSupport, topicAccess(),
                AccessTestFixtures.resolver());
        var chat = chatWithSelection(selection);
        chat.put(EXERCISE_TYPE, ExerciseType.MATCHING);
        chat.put(EXERCISE_TOPIC, NoTopic.INSTANCE);

        var result = transition.transit(chat, Action.callback("exdone", 1));

        assertThat(result).isInstanceOf(ActionResult.TextMessages.class);
        assertThat(chat.getState()).isEqualTo(ChatState.EXERCISE_REVIEW);
        assertThat(chat.get(EXERCISE_ID, ExerciseId.class)).isNotNull();
        verifyNoInteractions(rateLimit);
        var captor = ArgumentCaptor.forClass(GenerateExerciseCommand.class);
        verify(generateExercise).execute(captor.capture());
        assertThat(captor.getValue().type()).isEqualTo(ExerciseType.MATCHING);
        assertThat(captor.getValue().topic()).isEqualTo(NoTopic.INSTANCE);
        assertThat(captor.getValue().wordIds()).hasSize(4);
    }

    @Test
    void shouldKeepSelectionAndShowNoticeWhenMatchingHasThreePairs() {
        var generateExercise = mock(GenerateExercise.class);
        var rateLimit = allowingSupport();
        var words = wordProjections(4);
        when(findWords.findByDictionaryId(dictionaryId)).thenReturn(words);
        when(studentQuery.getCefrLevel(studentId)).thenReturn(Optional.of(CefrLevel.B1));
        when(generateExercise.execute(any())).thenThrow(new InsufficientMatchingPairsException(3, 4));
        var selected = words.stream().limit(3).map(word -> word.id().value().toString())
                .collect(Collectors.toSet());
        var transition = new GenerateCbAwaitingExerciseWordSelectionTransition(true, support, generateExercise,
                new ChatbotExerciseGenerationProperties(), rateLimit, optionsSupport, topicAccess(),
                AccessTestFixtures.resolver());
        var chat = chatWithSelection(selected);
        chat.put(EXERCISE_TYPE, ExerciseType.MATCHING);
        chat.put(EXERCISE_TOPIC, NoTopic.INSTANCE);

        var result = transition.transit(chat, Action.callback("exdone", 1));

        assertThat(result).isInstanceOf(ActionResult.EditMessageText.class);
        var edit = (ActionResult.EditMessageText) result;
        assertThat(edit.text()).contains(Messages.MATCHING_NOT_ENOUGH_PAIRS.formatted(3, 4))
                .contains("Подходящих пар: 3 из 4");
        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_WORD_SELECTION);
        assertThat(chat.getStringSet(WORD_SELECTION)).isEqualTo(selected);
        assertThat(chat.get(EXERCISE_TYPE, ExerciseType.class)).isEqualTo(ExerciseType.MATCHING);
        assertThat(chat.get(EXERCISE_TOPIC, com.hydroyura.eta.exercise.api.exercise.ExerciseTopic.class))
                .isEqualTo(NoTopic.INSTANCE);
        assertThat(chat.get(EXERCISE_ID, ExerciseId.class)).isNull();
        verifyNoInteractions(rateLimit);
        verify(generateExercise).execute(any());
    }

    @ParameterizedTest
    @ValueSource(ints = {0,
            4})
    void shouldKeepSelectionAndShowNoticeWhenMatchingContinuedWithoutWords(int selectedCount) {
        var words = wordProjections(4);
        var selected = words.stream().limit(selectedCount).map(word -> word.id().value().toString())
                .collect(Collectors.toSet());
        assertMatchingWordRequirement(false, selected, words);
    }

    @Test
    void shouldShowMatchingWordRequirementWhenDoneWithNoSelection() {
        assertMatchingWordRequirement(true, Set.of(), wordProjections(4));
    }

    private void assertMatchingWordRequirement(boolean withWords, Set<String> selected, Set<WordProjection> words) {
        var generateExercise = mock(GenerateExercise.class);
        var rateLimit = mock(LlmRateLimitSupport.class);
        when(findWords.findByDictionaryId(dictionaryId)).thenReturn(words);
        var transition = new GenerateCbAwaitingExerciseWordSelectionTransition(withWords, support, generateExercise,
                new ChatbotExerciseGenerationProperties(), rateLimit, optionsSupport, topicAccess(),
                AccessTestFixtures.resolver());
        var chat = chatWithSelection(selected);
        chat.put(EXERCISE_TYPE, ExerciseType.MATCHING);
        chat.put(EXERCISE_TOPIC, NoTopic.INSTANCE);
        chat.put(WORD_FILTER, "ALL");
        chat.put(SELECTION_PAGE, 0);
        var before = chat.contextView();

        var result = transition.transit(chat, Action.callback(withWords ? "exdone" : "excont", 1));

        assertThat(result).isInstanceOfSatisfying(ActionResult.EditMessageText.class, edit -> {
            assertThat(edit.text()).contains(Messages.MATCHING_WORDS_REQUIRED).doesNotContain("Подходящих пар:");
            assertThat(edit.keyboard().stream().flatMap(List::stream).map(ActionResult.InlineButton::callbackData))
                    .contains("exdone").doesNotContain("excont");
        });
        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_WORD_SELECTION);
        assertThat(chat.contextView()).isEqualTo(before);
        var id = words.iterator().next().id().value().toString();
        new WordToggleCbAwaitingExerciseWordSelectionTransition(support)
                .transit(chat, Action.callback("exword:" + id, 1));
        assertThat(chat.getStringSet(WORD_SELECTION).contains(id)).isNotEqualTo(selected.contains(id));
        verifyNoInteractions(rateLimit, generateExercise);
    }

    @Test
    void shouldKeepLlmTypesQuotaAndContinueWithoutWordsBehaviour() {
        var generateExercise = mock(GenerateExercise.class);
        var rateLimit = allowingSupport();
        when(studentQuery.getCefrLevel(studentId)).thenReturn(Optional.of(CefrLevel.B1));
        when(generateExercise.execute(any())).thenReturn(exercise());
        var transition = new GenerateCbAwaitingExerciseWordSelectionTransition(false, support, generateExercise,
                new ChatbotExerciseGenerationProperties(), rateLimit, optionsSupport, topicAccess(),
                AccessTestFixtures.resolver());
        var chat = chatWithSelection(Set.of());
        chat.put(EXERCISE_TYPE, ExerciseType.MULTIPLE_CHOICE);
        chat.put(EXERCISE_TOPIC, new CatalogTopic("present-simple"));

        transition.transit(chat, Action.callback("excont", 1));

        assertThat(chat.getState()).isEqualTo(ChatState.EXERCISE_REVIEW);
        verify(rateLimit, times(1)).allowed(any(), any());
        verify(generateExercise).execute(any());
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

    private static LlmRateLimitSupport allowingSupport() {
        var support = mock(LlmRateLimitSupport.class);
        when(support.allowed(any(), any())).thenReturn(true);
        return support;
    }

    private static LlmRateLimitSupport rejectingSupport() {
        var support = mock(LlmRateLimitSupport.class);
        when(support.allowed(any(), any(LlmRateGroup.class))).thenReturn(false);
        return support;
    }

    private Chat chatWithSelection(Set<String> selection) {
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.AWAITING_EXERCISE_WORD_SELECTION);
        chat.put(SELECTED_STUDENT_ID, studentId.value().toString());
        chat.put(SELECTED_STUDENT_NAME, "Anna");
        chat.putStringSet(WORD_SELECTION, selection);
        chat.put(WORD_FILTER, "ALL");
        chat.put(SELECTION_PAGE, 0);
        return chat;
    }

    private ExerciseDto exercise() {
        return new ExerciseDto(ExerciseId.generate(), ExerciseType.FILL_IN_THE_BLANK, new CustomTopic("Animals"), null,
                "content", List.of("answer"), List.of(new ExerciseItem("I travel ___", List.of(), "travelled")),
                ExerciseStatus.GENERATED);
    }

    private ExerciseDto matchingExercise() {
        var pool = List.of("перевод1", "перевод2", "перевод3", "перевод4");
        return new ExerciseDto(ExerciseId.generate(), ExerciseType.MATCHING, NoTopic.INSTANCE, null, "content",
                List.of("перевод1", "перевод2", "перевод3", "перевод4"),
                List.of(new ExerciseItem("word1", pool, "перевод1"), new ExerciseItem("word2", pool, "перевод2"),
                        new ExerciseItem("word3", pool, "перевод3"),
                        new ExerciseItem("word4", pool, "перевод4")), ExerciseStatus.GENERATED);
    }
}
