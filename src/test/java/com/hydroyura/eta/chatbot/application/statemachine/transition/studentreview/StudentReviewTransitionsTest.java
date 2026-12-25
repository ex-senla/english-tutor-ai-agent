package com.hydroyura.eta.chatbot.application.statemachine.transition.studentreview;

import com.hydroyura.eta.chatbot.application.config.properties.ChatbotExerciseGenerationProperties;
import com.hydroyura.eta.chatbot.application.config.properties.ChatbotPaginationProperties;
import com.hydroyura.eta.chatbot.application.config.properties.ChatbotReviewProperties;
import com.hydroyura.eta.chatbot.application.statemachine.transition.AccessTestFixtures;
import com.hydroyura.eta.chatbot.application.statemachine.transition.LlmRateLimitSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.StudentOptionsSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.StudentOptionsTestFixture;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.domain.chat.ContextKey;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.api.dictionary.FindDueWords;
import com.hydroyura.eta.dictionary.api.word.DueWords;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.api.word.ReviewWordProjection;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.dictionary.api.word.WordStatus;
import com.hydroyura.eta.exercise.api.exercise.ExerciseDto;
import com.hydroyura.eta.exercise.api.exercise.ExerciseGenerationException;
import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseItem;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.exercise.GenerateExercise;
import com.hydroyura.eta.exercise.api.exercise.GenerateExerciseCommand;
import com.hydroyura.eta.exercise.api.exercise.ReviewTopic;
import com.hydroyura.eta.exercise.domain.exercise.ExerciseStatus;
import com.hydroyura.eta.student.api.student.CefrLevel;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.api.student.StudentQuery;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_THEMATIC_TOPIC;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_TOPIC;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_TYPE;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.REVIEW_PAGE;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_NAME;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_SELECTION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class StudentReviewTransitionsTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 3, 10);

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-03-10T23:30:00Z"), ZoneOffset.UTC);

    private static final StudentId STUDENT_ID = StudentId.generate();

    private StudentQuery studentQuery;

    private FindDueWords findDueWords;

    private StudentReviewSupport support;

    private StudentOptionsSupport optionsSupport;

    private LlmRateLimitSupport rateLimitSupport;

    private GenerateExercise generateExercise;

    private ChatbotReviewProperties reviewProperties;

    private ChatbotExerciseGenerationProperties generationProperties;

    private StudentReviewTransitionsTest self;

    @BeforeEach
    void setUp() {
        studentQuery = mock(StudentQuery.class);
        findDueWords = mock(FindDueWords.class);
        rateLimitSupport = mock(LlmRateLimitSupport.class);
        generateExercise = mock(GenerateExercise.class);
        reviewProperties = new ChatbotReviewProperties();
        generationProperties = new ChatbotExerciseGenerationProperties();
        when(studentQuery.getDictionaryId(STUDENT_ID)).thenReturn(Optional.of(DictionaryId.generate()));
        when(studentQuery.getCefrLevel(STUDENT_ID)).thenReturn(Optional.of(CefrLevel.B1));
        when(rateLimitSupport.allowed(any(), any())).thenReturn(true);
        support = new StudentReviewSupport(studentQuery, findDueWords, new ChatbotPaginationProperties(), CLOCK);
        optionsSupport = StudentOptionsTestFixture.chat(1L).student(STUDENT_ID, "Анна").build();
    }

    // ------------------------------------------------------------------ open

    @Test
    void openShouldEnterStudentReviewAndEditActiveMenu() {
        when(findDueWords.execute(any(), any())).thenReturn(dueWords(2));
        var chat = studentOptionsChat();

        var result = new OpenCbStudentOptionsTransition(support).transit(chat, Action.callback("review:open", 5));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_REVIEW);
        assertThat(chat.get(REVIEW_PAGE, Integer.class)).isZero();
        assertThat(result).isInstanceOfSatisfying(ActionResult.EditMessageText.class, edit -> {
            assertThat(edit.messageId()).isEqualTo(5);
            assertThat(edit.text()).contains("word1: перевод (📛 Существительное, 🆕 Новое), повтор: 10.03.2026");
            assertThat(edit.keyboard()).hasSize(2);
        });
    }

    @Test
    void openWithNoDueWordsShouldShowEmptyScreenAndOnlyBackButton() {
        when(findDueWords.execute(any(), any())).thenReturn(dueWords(0));
        var chat = studentOptionsChat();

        var result = new OpenCbStudentOptionsTransition(support).transit(chat, Action.callback("review:open", 5));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_REVIEW);
        assertThat(result).isInstanceOfSatisfying(ActionResult.EditMessageText.class, edit -> {
            assertThat(edit.text()).isEqualTo(Messages.REVIEW_EMPTY);
            assertThat(edit.keyboard()).containsExactly(List.of(
                    new ActionResult.InlineButton(Buttons.BACK_TO_STUDENT, "review:back")));
        });
    }

    @Test
    void staleOpenPayloadInStudentOptionsShouldReturnUseButtonsAndKeepState() {
        var chat = studentOptionsChat();
        var before = chat.contextView();

        var result = new OpenCbStudentOptionsTransition(support).transit(chat, Action.callback("review:page:next", 5));

        assertThat(result).isEqualTo(new ActionResult.TextResponse(Messages.USE_BUTTONS_BELOW));
        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(chat.contextView()).isEqualTo(before);
        verifyNoInteractions(findDueWords);
    }

    // ------------------------------------------------------------------ pagination

    @Test
    void pageShouldSliceDueWordsAndShowIndicator() {
        when(findDueWords.execute(any(), any())).thenReturn(dueWords(10));
        var chat = studentReviewChat(0);
        var page = new PageCbStudentReviewTransition(support);

        var first = new ReviewCbStudentReviewTransition(page, mock(StartCbStudentReviewTransition.class),
                new BackCbStudentReviewTransition(optionsSupport))
                .transit(chat, Action.callback("review:page:next", 5));

        assertThat(chat.get(REVIEW_PAGE, Integer.class)).isEqualTo(1);
        assertThat(first).isInstanceOfSatisfying(ActionResult.EditMessageText.class, edit -> {
            assertThat(edit.text()).contains("Страница 2/2").doesNotContain("word0").contains("word8", "word9");
            assertThat(edit.keyboard().get(0)).extracting(ActionResult.InlineButton::callbackData)
                    .containsExactly("review:page:prev");
        });
    }

    @Test
    void outOfRangePageShouldClampToLastExistingPage() {
        when(findDueWords.execute(any(), any())).thenReturn(dueWords(10));
        var chat = studentReviewChat(5);

        var result = support.render(chat, 5);

        assertThat(result).isInstanceOfSatisfying(ActionResult.EditMessageText.class,
                edit -> assertThat(edit.text()).contains("Страница 2/2"));
    }

    // ------------------------------------------------------------------ back

    @Test
    void backShouldReturnToStudentOptionsAndClearReviewPage() {
        var chat = studentReviewChat(1);

        var result = new BackCbStudentReviewTransition(optionsSupport)
                .transit(chat, Action.callback("review:back", 5));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(chat.contextView()).doesNotContainKey(REVIEW_PAGE.getValue());
        assertThat(result).isInstanceOfSatisfying(ActionResult.EditMessageText.class,
                edit -> assertThat(edit.keyboard().get(0).get(0).text()).isEqualTo(Buttons.START_LESSON));
    }

    // ------------------------------------------------------------------ start ("Повторить сейчас")

    @Test
    void startWithNoDueWordsShouldStayOnScreenWithoutQuotaOrGeneration() {
        when(findDueWords.execute(any(), any())).thenReturn(dueWords(0));
        var chat = studentReviewChat(0);
        var transition = startTransition();

        var result = transition.transit(chat, Action.callback("review:now", 5));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_REVIEW);
        assertThat(result).isInstanceOfSatisfying(ActionResult.EditMessageText.class,
                edit -> assertThat(edit.text()).isEqualTo(Messages.REVIEW_EMPTY));
        verifyNoInteractions(rateLimitSupport, generateExercise);
    }

    @Test
    void startShouldFailOnRateLimitAndResetToStudentOptions() {
        when(findDueWords.execute(any(), any())).thenReturn(dueWords(2));
        when(rateLimitSupport.allowed(1L, com.hydroyura.eta.chatbot.application.ratelimit.LlmRateGroup.GENERATE))
                .thenReturn(false);
        var chat = studentReviewChat(0);
        chat.put(EXERCISE_TYPE, ExerciseType.FILL_IN_THE_BLANK);
        chat.put(EXERCISE_TOPIC, ReviewTopic.INSTANCE);
        chat.putStringSet(WORD_SELECTION, Set.of("id"));

        var result = startTransition().transit(chat, Action.callback("review:now", 5));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithInlineKeyboard.class,
                inline -> assertThat(inline.text()).isEqualTo(Messages.LLM_RATE_LIMIT_EXCEEDED));
        assertThat(chat.contextView()).doesNotContainKeys(EXERCISE_TYPE.getValue(), EXERCISE_TOPIC.getValue(),
                WORD_SELECTION.getValue(), EXERCISE_ID.getValue());
        verifyNoInteractions(generateExercise);
    }

    @Test
    void startShouldFetchDueWordsThenQuotaThenGenerateWithTwiceDueCount() {
        when(findDueWords.execute(any(), any())).thenReturn(dueWords(2));
        when(generateExercise.execute(any())).thenReturn(exercise());
        var chat = studentReviewChat(0);
        chat.put(EXERCISE_THEMATIC_TOPIC, "Old theme");

        var result = startTransition().transit(chat, Action.callback("review:now", 5));

        InOrder order = inOrder(findDueWords, rateLimitSupport, generateExercise);
        order.verify(findDueWords).execute(any(), eq(TODAY));
        order.verify(rateLimitSupport).allowed(1L,
                com.hydroyura.eta.chatbot.application.ratelimit.LlmRateGroup.GENERATE);
        order.verify(generateExercise).execute(any());

        var captor = ArgumentCaptor.forClass(GenerateExerciseCommand.class);
        verify(generateExercise).execute(captor.capture());
        var command = captor.getValue();
        assertThat(command.type()).isEqualTo(ExerciseType.FILL_IN_THE_BLANK);
        assertThat(command.topic()).isEqualTo(ReviewTopic.INSTANCE);
        assertThat(command.thematicTopic()).isNull();
        assertThat(command.itemCount()).isEqualTo(4);
        assertThat(command.wordIds()).hasSize(2);
        assertThat(command.cefrLevel()).isEqualTo("B1");

        assertThat(chat.getState()).isEqualTo(ChatState.EXERCISE_REVIEW);
        assertThat(chat.get(EXERCISE_TYPE, ExerciseType.class)).isEqualTo(ExerciseType.FILL_IN_THE_BLANK);
        assertThat(chat.get(EXERCISE_TOPIC, com.hydroyura.eta.exercise.api.exercise.ExerciseTopic.class))
                .isEqualTo(ReviewTopic.INSTANCE);
        assertThat(chat.contextView()).doesNotContainKey(EXERCISE_THEMATIC_TOPIC.getValue());
        assertThat(chat.getStringSet(WORD_SELECTION)).hasSize(2);
        assertThat(chat.get(EXERCISE_ID, ExerciseId.class)).isNotNull();
        assertThat(result).isInstanceOf(ActionResult.TextMessages.class);
    }

    @Test
    void startWithSingleDueWordShouldPassItemCountTwo() {
        when(findDueWords.execute(any(), any())).thenReturn(dueWords(1));
        when(generateExercise.execute(any())).thenReturn(exercise());
        var chat = studentReviewChat(0);

        startTransition().transit(chat, Action.callback("review:now", 5));

        var captor = ArgumentCaptor.forClass(GenerateExerciseCommand.class);
        verify(generateExercise).execute(captor.capture());
        assertThat(captor.getValue().itemCount()).isEqualTo(2);
        assertThat(captor.getValue().wordIds()).hasSize(1);
    }

    @Test
    void startShouldTakeAtMostMaxWordsDueWordsInReadOrder() {
        reviewProperties.setMaxWords(3);
        var due = dueWords(5);
        when(findDueWords.execute(any(), any())).thenReturn(due);
        when(generateExercise.execute(any())).thenReturn(exercise());
        var chat = studentReviewChat(0);

        startTransition().transit(chat, Action.callback("review:now", 5));

        var captor = ArgumentCaptor.forClass(GenerateExerciseCommand.class);
        verify(generateExercise).execute(captor.capture());
        var command = captor.getValue();
        var expected = due.words().stream().limit(3).map(ReviewWordProjection::id).toList();
        assertThat(command.wordIds()).containsExactlyInAnyOrderElementsOf(expected);
        assertThat(command.itemCount()).isEqualTo(6);
    }

    @Test
    void startShouldUseDefaultMaxWordsTenForManyDueWords() {
        when(findDueWords.execute(any(), any())).thenReturn(dueWords(15));
        when(generateExercise.execute(any())).thenReturn(exercise());
        var chat = studentReviewChat(0);

        startTransition().transit(chat, Action.callback("review:now", 5));

        var captor = ArgumentCaptor.forClass(GenerateExerciseCommand.class);
        verify(generateExercise).execute(captor.capture());
        assertThat(captor.getValue().wordIds()).hasSize(10);
        assertThat(captor.getValue().itemCount()).isEqualTo(20);
    }

    @Test
    void startShouldResetToStudentOptionsOnGenerationFailure() {
        generationProperties.setErrorMessage("ошибка генерации");
        when(findDueWords.execute(any(), any())).thenReturn(dueWords(2));
        when(generateExercise.execute(any())).thenThrow(new ExerciseGenerationException("AI down"));
        var chat = studentReviewChat(0);

        var result = startTransition().transit(chat, Action.callback("review:now", 5));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithInlineKeyboard.class,
                inline -> assertThat(inline.text()).isEqualTo("ошибка генерации"));
        assertThat(chat.contextView()).doesNotContainKeys(EXERCISE_ID.getValue(), EXERCISE_TYPE.getValue(),
                EXERCISE_TOPIC.getValue(), EXERCISE_THEMATIC_TOPIC.getValue(), WORD_SELECTION.getValue(),
                ContextKey.SELECTION_PAGE.getValue());
    }

    @Test
    void unknownReviewPayloadInStudentReviewShouldReturnUseButtonsWithoutMutation() {
        var chat = studentReviewChat(0);
        var before = chat.contextView();

        var result = new ReviewCbStudentReviewTransition(new PageCbStudentReviewTransition(support),
                startTransition(), new BackCbStudentReviewTransition(optionsSupport))
                .transit(chat, Action.callback("review:bogus", 5));

        assertThat(result).isEqualTo(new ActionResult.TextResponse(Messages.USE_BUTTONS_BELOW));
        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_REVIEW);
        assertThat(chat.contextView()).isEqualTo(before);
        verifyNoInteractions(findDueWords, rateLimitSupport, generateExercise);
    }

    @Test
    void reviewNowShouldReReadDueWordsInsteadOfUsingCachedScreen() {
        when(findDueWords.execute(any(), any()))
                .thenReturn(dueWords(2))
                .thenReturn(dueWords(0));
        when(generateExercise.execute(any())).thenReturn(exercise());
        var chat = studentReviewChat(0);

        var firstRead = support.render(chat, 5);
        assertThat(firstRead).isInstanceOf(ActionResult.EditMessageText.class);

        var result = startTransition().transit(chat, Action.callback("review:now", 5));

        assertThat(result).isInstanceOfSatisfying(ActionResult.EditMessageText.class,
                edit -> assertThat(edit.text()).isEqualTo(Messages.REVIEW_EMPTY));
        verify(findDueWords, times(2)).execute(any(), eq(TODAY));
        verify(generateExercise, never()).execute(any());
    }

    // ------------------------------------------------------------------ helpers

    private StartCbStudentReviewTransition startTransition() {
        return new StartCbStudentReviewTransition(support, AccessTestFixtures.resolver(), rateLimitSupport,
                generateExercise, generationProperties, reviewProperties, optionsSupport);
    }

    private static Chat studentOptionsChat() {
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.STUDENT_OPTIONS);
        chat.put(SELECTED_STUDENT_ID, STUDENT_ID.value().toString());
        chat.put(SELECTED_STUDENT_NAME, "Анна");
        return chat;
    }

    private static Chat studentReviewChat(int page) {
        var chat = studentOptionsChat();
        chat.updateState(ChatState.STUDENT_REVIEW);
        chat.put(REVIEW_PAGE, page);
        return chat;
    }

    private static DueWords dueWords(int count) {
        var words = new ArrayList<ReviewWordProjection>();
        for (var i = 0; i < count; i++) {
            words.add(new ReviewWordProjection(WordInfoId.generate(), "word" + i, List.of("перевод"),
                    PartOfSpeech.NOUN, WordStatus.NEW, TODAY));
        }
        return new DueWords(words, words.size());
    }

    private static ExerciseDto exercise() {
        return new ExerciseDto(ExerciseId.generate(), ExerciseType.FILL_IN_THE_BLANK, ReviewTopic.INSTANCE, null,
                "1. I ___ to school.", List.of("go"),
                List.of(new ExerciseItem("I ___ to school.", List.of(), "go")), ExerciseStatus.GENERATED);
    }

    private static <T> T eq(T value) {
        return org.mockito.ArgumentMatchers.eq(value);
    }
}
