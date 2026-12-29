package com.hydroyura.eta.chatbot.application.config.flow;

import com.hydroyura.eta.chatbot.application.config.properties.ChatbotExerciseGenerationProperties;
import com.hydroyura.eta.chatbot.application.config.properties.ChatbotPaginationProperties;
import com.hydroyura.eta.chatbot.application.ratelimit.LlmRateLimiter;
import com.hydroyura.eta.chatbot.application.statemachine.StateMachine;
import com.hydroyura.eta.chatbot.application.statemachine.transition.AccessTestFixtures;
import com.hydroyura.eta.chatbot.application.statemachine.transition.ActiveMenuSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.LlmRateLimitSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.StudentOptionsSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisetopic.TopicFlowSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisewordselection.ExerciseWordSelectionSupport;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.ContextualButtonResponder;
import com.hydroyura.eta.chatbot.view.ContextualCommandResponder;
import com.hydroyura.eta.chatbot.view.DefaultResponsesConfig;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.chatbot.view.exercise.ExerciseView;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.api.dictionary.FindWords;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.dictionary.api.word.WordProjection;
import com.hydroyura.eta.dictionary.api.word.WordStatus;
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseDto;
import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseItem;
import com.hydroyura.eta.exercise.domain.exercise.ExerciseStatus;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.exercise.FeedbackRating;
import com.hydroyura.eta.exercise.api.exercise.RateExerciseResult;
import com.hydroyura.eta.exercise.api.exercise.FindExercise;
import com.hydroyura.eta.exercise.api.exercise.GenerateExercise;
import com.hydroyura.eta.exercise.api.exercise.NoTopic;
import com.hydroyura.eta.exercise.api.exercise.RateExercise;
import com.hydroyura.eta.exercise.api.exercise.TopicAccess;
import com.hydroyura.eta.exercise.api.exercise.ValidateCustomTopic;
import com.hydroyura.eta.exercise.api.interactive.PublishInteractiveExercise;
import com.hydroyura.eta.generator.api.document.GenerateExercisePdf;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.api.student.StudentQuery;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import static com.hydroyura.eta.chatbot.domain.chat.ChatState.*;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class ExerciseFlowRegistrarTest {

    private static final String STUDENT_ID = "00000000-0000-0000-0000-000000000001";

    private static final String WORD_ID = "00000000-0000-0000-0000-000000000002";

    private static final Map<ChatState, List<String>> CALLBACKS = Map.of(
            AWAITING_EXERCISE_TOPIC, List.of("topicnav:present", "topic:present-simple", "topicsearch", "topicself",
                    "topicpg:next"),
            AWAITING_CUSTOM_TOPIC, List.of("topicconfirm:back"),
            AWAITING_EXERCISE_TOPIC_CONFIRM, List.of("topicconfirm:use", "topiccatalog:present-simple"),
            AWAITING_EXERCISE_THEMATIC_TOPIC, List.of("topicskip"),
            AWAITING_EXERCISE_WORD_SELECTION, List.of("exword:" + WORD_ID, "exfilter:all", "expg:next", "exback",
                    "exdone", "excont"));

    private final TopicFlowSupport topics = mock(TopicFlowSupport.class);

    private final ValidateCustomTopic validator = mock(ValidateCustomTopic.class);

    private final ExerciseWordSelectionSupport words = mock(ExerciseWordSelectionSupport.class);

    private final GenerateExercise generate = mock(GenerateExercise.class);

    private final FindExercise find = mock(FindExercise.class);

    private final PublishInteractiveExercise publish = mock(PublishInteractiveExercise.class);

    private final GenerateExercisePdf pdf = mock(GenerateExercisePdf.class);

    private final LlmRateLimiter limiter = mock(LlmRateLimiter.class);

    private final StudentOptionsSupport options = mock(StudentOptionsSupport.class);

    private final TopicAccess access = mock(TopicAccess.class);

    private final RateExercise rate = mock(RateExercise.class);

    private StateMachine machine;

    @BeforeEach
    void registerTransitions() {
        when(limiter.tryAcquire(any(), any())).thenReturn(true);
        machine = registeredMachine(words);
    }

    private StateMachine registeredMachine(ExerciseWordSelectionSupport support) {
        var stateMachine = new StateMachine(new DefaultResponsesConfig().defaultResponses(),
                new ContextualCommandResponder(), new ContextualButtonResponder());
        var resolver = AccessTestFixtures.resolver();
        new ExerciseFlowRegistrar(topics, validator, support, generate, find, publish, pdf,
                new ChatbotExerciseGenerationProperties(), new LlmRateLimitSupport(resolver, limiter), options,
                access, resolver, rate).register(stateMachine);
        return stateMachine;
    }

    @ParameterizedTest
    @ValueSource(strings = {"opencloze",
            "sentencetransformation"})
    void obsoleteTypeCallbacksOutsideChoiceKeepTheirState(String payload) {
        var removed = payload.equals("opencloze") ? ExerciseType.OPEN_CLOZE : ExerciseType.SENTENCE_TRANSFORMATION;
        for (var state : ChatState.values()) {
            if (state == AWAITING_EXERCISE_TYPE) {
                continue;
            }
            for (var type : List.of(ExerciseType.FILL_IN_THE_BLANK, removed)) {
                var chat = chat(state, type);
                chat.put(EXERCISE_ID, ExerciseId.generate());
                var before = chat.contextView();
                var expected = switch (state) {
                    case INITIAL -> Messages.WELCOME;
                    case AWAITING_REGISTRATION_NAME -> Messages.ENTER_YOUR_NAME;
                    default -> Messages.BUTTON_NOT_ACTIVE;
                };
                assertThat(machine.applyAction(chat, Action.callback("exercise:" + payload, 1)))
                        .isEqualTo(new ActionResult.TextResponse(expected));
                assertThat(chat.getState()).isEqualTo(state);
                assertThat(chat.contextView()).isEqualTo(before);
            }
        }
        assertNoSetupInteractions();
        verifyNoInteractions(find);
    }

    @ParameterizedTest
    @EnumSource(value = ExerciseType.class, names = {"OPEN_CLOZE",
            "SENTENCE_TRANSFORMATION"})
    void allRegisteredSetupContinuationsRejectBeforeSideEffects(ExerciseType removed) {
        CALLBACKS.forEach((state, callbacks) -> callbacks.forEach(callback -> {
            assertSetupReject(chat(state, removed), Action.callback(callback, 1));
            if (List.of("exdone", "excont").contains(callback)) {
                var empty = chat(state, removed);
                empty.putStringSet(WORD_SELECTION, Set.of());
                assertSetupReject(empty, Action.callback(callback, 1));
            }
        }));
        for (var state : List.of(AWAITING_EXERCISE_TOPIC, AWAITING_CUSTOM_TOPIC, AWAITING_EXERCISE_THEMATIC_TOPIC)) {
            assertSetupReject(chat(state, removed), new Action.Input("Reported Speech"));
        }
        assertNoSetupInteractions();
        verifyNoInteractions(find);
    }

    @ParameterizedTest
    @EnumSource(value = ExerciseType.class, names = {"OPEN_CLOZE",
            "SENTENCE_TRANSFORMATION"})
    void cancelAndSelectionBackAreNotIntercepted(ExerciseType removed) {
        var keyboard = List.of(List.of(new ActionResult.InlineButton("Exercise", "action:exercise")));
        when(options.options(any(), eq(1), eq("Anna")))
                .thenReturn(new ActionResult.EditMessageText(1, "Anna", keyboard));
        when(options.optionsFresh(any(), eq("Anna"))).thenReturn(new ActionResult.TextWithInlineKeyboard("Anna",
                keyboard));
        new CancelFlowRegistrar(null, mock(ActiveMenuSupport.class), options).register(machine);
        CALLBACKS.keySet().forEach(state -> assertExit(chat(state, removed), new Action.Command("/cancel"), keyboard));
        assertExit(chat(AWAITING_EXERCISE_WORD_SELECTION, removed), Action.callback("exselback", 1), keyboard);
        assertNoSetupInteractions();
        verifyNoInteractions(find);
    }

    @ParameterizedTest
    @ValueSource(strings = {"exdone",
            "excont"})
    void missingTypeReturnsToNormalChoiceWithoutDefault(String data) {
        var chat = chat(AWAITING_EXERCISE_WORD_SELECTION, null);
        assertThat(machine.applyAction(chat, Action.callback(data, 1))).isEqualTo(ExerciseView.exerciseTypeEdit(1));
        assertThat(chat.getState()).isEqualTo(AWAITING_EXERCISE_TYPE);
        assertThat(chat.contextView()).containsEntry("selectedStudentId", STUDENT_ID).doesNotContainKey("exerciseType");
        assertNoSetupInteractions();
    }

    @ParameterizedTest
    @CsvSource({"exdone,0",
            "excont,0",
            "excont,4"})
    void matchingWordRequirementPreservesSelectionOnRegisteredRoutes(String callback, int selectedCount) {
        var studentQuery = mock(StudentQuery.class);
        var findWords = mock(FindWords.class);
        var dictionary = new DictionaryId(UUID.fromString(STUDENT_ID));
        var projections = IntStream.rangeClosed(1, 4)
                .mapToObj(index -> new WordProjection(new WordInfoId(new UUID(0, index)), "word" + index,
                        List.of("перевод" + index), PartOfSpeech.NOUN, WordStatus.NEW)).toList();
        when(studentQuery.getDictionaryId(new StudentId(UUID.fromString(STUDENT_ID)))).thenReturn(Optional.of(
                dictionary));
        when(findWords.findByDictionaryId(dictionary)).thenReturn(Set.copyOf(projections));
        var pagination = new ChatbotPaginationProperties();
        pagination.setPageSize(2);
        var routes = registeredMachine(new ExerciseWordSelectionSupport(studentQuery, findWords, pagination));
        var initialSelection = projections.stream().limit(selectedCount).map(word -> word.id().value().toString())
                .collect(Collectors.toUnmodifiableSet());
        var chat = chat(AWAITING_EXERCISE_WORD_SELECTION, ExerciseType.MATCHING);
        chat.put(EXERCISE_TOPIC, NoTopic.INSTANCE);
        chat.put(WORD_FILTER, "NEW");
        chat.put(SELECTION_PAGE, 1);
        chat.putStringSet(WORD_SELECTION, new HashSet<>(initialSelection));
        var before = new HashMap<>(chat.contextView());
        before.put(WORD_SELECTION.getValue(), initialSelection);
        var toggleId = projections.get(2).id().value().toString();
        var toggle = "exword:" + toggleId;

        assertThat(routes.applyAction(chat, Action.callback(callback, 7)))
                .isInstanceOfSatisfying(ActionResult.EditMessageText.class, edit -> {
                    assertThat(edit.messageId()).isEqualTo(7);
                    assertThat(edit.text()).contains(Messages.MATCHING_WORDS_REQUIRED, "2/2")
                            .doesNotContain(Messages.WORD_SELECTION_EMPTY_WARNING, "Подходящих пар:");
                    var buttons = edit.keyboard().stream().flatMap(List::stream).toList();
                    assertThat(buttons).extracting(ActionResult.InlineButton::callbackData)
                            .contains("exdone", toggle).doesNotContain("excont");
                    assertThat(buttons).filteredOn(button -> button.callbackData().equals(toggle)).singleElement()
                            .satisfies(button -> assertThat(button.text()).startsWith(selectedCount == 0 ? "○ "
                                    : "✓ "));
                });
        assertThat(chat.getState()).isEqualTo(AWAITING_EXERCISE_WORD_SELECTION);
        assertThat(chat.getStringSet(WORD_SELECTION)).isEqualTo(initialSelection);
        assertThat(chat.contextView()).isEqualTo(before);

        var toggled = new HashSet<>(initialSelection);
        if (!toggled.remove(toggleId)) {
            toggled.add(toggleId);
        }
        assertThat(routes.applyAction(chat, Action.callback(toggle, 7)))
                .isInstanceOfSatisfying(ActionResult.EditMessageText.class, edit -> {
                    assertThat(edit.messageId()).isEqualTo(7);
                    assertThat(edit.text()).contains("2/2");
                    assertThat(edit.keyboard().stream().flatMap(List::stream))
                            .filteredOn(button -> button.callbackData().equals(toggle)).singleElement()
                            .satisfies(button -> assertThat(button.text()).startsWith(selectedCount == 0 ? "✓ "
                                    : "○ "));
                });
        assertThat(chat.getState()).isEqualTo(AWAITING_EXERCISE_WORD_SELECTION);
        assertThat(chat.get(WORD_FILTER, String.class)).isEqualTo("NEW");
        assertThat(chat.get(SELECTION_PAGE, Integer.class)).isEqualTo(1);
        assertThat(chat.getStringSet(WORD_SELECTION)).isEqualTo(toggled);
        verifyNoInteractions(generate, limiter, publish, pdf);
    }

    @ParameterizedTest
    @EnumSource(value = ExerciseType.class, names = {"OPEN_CLOZE",
            "SENTENCE_TRANSFORMATION"})
    void remarkRejectionChecksBothSourcesWithoutRereadingOrAccessingGeneration(ExerciseType removed) {
        for (var state : List.of(EXERCISE_REVIEW, AWAITING_EXERCISE_REMARK)) {
            assertRemarkRejected(state, removed, removed, true);
            assertRemarkRejected(state, ExerciseType.FILL_IN_THE_BLANK, removed, true);
            assertRemarkRejected(state, null, removed, true);
            assertRemarkRejected(state, removed, ExerciseType.FILL_IN_THE_BLANK, true);
            assertRemarkRejected(state, removed, null, true);
            assertRemarkRejected(state, removed, null, false);
            assertRemarkRejected(state, null, null, false);
        }
        assertNoSetupInteractions();
    }

    @ParameterizedTest
    @EnumSource(value = ExerciseType.class, names = {"OPEN_CLOZE",
            "SENTENCE_TRANSFORMATION"})
    void ratingAnArchivedTypeTargetsTheActiveIdWithoutEnteringRemark(ExerciseType type) {
        var chat = chat(EXERCISE_REVIEW, type);
        var id = ExerciseId.generate();
        chat.put(EXERCISE_ID, id);
        var context = chat.contextView();
        for (var rating : FeedbackRating.values()) {
            when(rate.execute(any())).thenReturn(new RateExerciseResult(rating, type, true));
            var good = rating == FeedbackRating.GOOD;
            var result = machine.applyAction(chat, Action.callback(good ? "exreview:good" : "exreview:bad", 1));
            assertThat(result).isEqualTo(new ActionResult.TextResponse(good ? Messages.EXERCISE_FEEDBACK_SAVED_GOOD
                    : Messages.EXERCISE_FEEDBACK_SAVED_BAD));
            verify(rate).execute(argThat(command -> command.exerciseId().equals(id) && command.rating() == rating));
            assertThat(chat.getState()).isEqualTo(EXERCISE_REVIEW);
            assertThat(chat.contextView()).isEqualTo(context);
        }
        verifyNoInteractions(find, generate, limiter, publish, pdf);
    }

    @ParameterizedTest
    @EnumSource(value = ExerciseType.class, names = {"FILL_IN_THE_BLANK",
            "MULTIPLE_CHOICE"})
    void permittedDtoRestoresMissingChatTypeBeforeOpeningRemark(ExerciseType type) {
        var chat = chat(EXERCISE_REVIEW, null);
        var id = ExerciseId.generate();
        chat.put(EXERCISE_ID, id);
        when(find.findById(id)).thenReturn(Optional.of(new ExerciseDto(id, type, new CatalogTopic("present-simple"),
                null, "saved", List.of("key"), List.of(new ExerciseItem("saved item", List.of(), "key")),
                ExerciseStatus.GENERATED)));
        assertThat(machine.applyAction(chat, Action.callback("exreview:remark", 1)))
                .isEqualTo(new ActionResult.TextResponse(Messages.EXERCISE_REMARK_PROMPT));
        assertThat(chat.getState()).isEqualTo(AWAITING_EXERCISE_REMARK);
        assertThat(chat.get(EXERCISE_TYPE, ExerciseType.class)).isEqualTo(type);
        verify(find).findById(id);
        assertNoSetupInteractions();
    }

    private void assertRemarkRejected(ChatState state, ExerciseType chatType, ExerciseType savedType, boolean hasId) {
        clearInvocations(find);
        var chat = chat(state, chatType);
        var id = ExerciseId.generate();
        if (hasId) {
            chat.put(EXERCISE_ID, id);
        }
        if (savedType != null) {
            var dto = new ExerciseDto(id, savedType, new CatalogTopic("present-simple"), null,
                    "saved", List.of("key"), List.of(new ExerciseItem("saved item", List.of(), "key")),
                    ExerciseStatus.GENERATED);
            when(find.findById(id)).thenReturn(Optional.of(dto));
        }
        var result = machine.applyAction(chat, state == EXERCISE_REVIEW ? Action.callback("exreview:remark", 1)
                : new Action.Input("change it"));
        if (hasId) {
            verify(find).findById(id);
        }
        verifyNoMoreInteractions(find);
        if (savedType != null) {
            assertThat(chat.getState()).isEqualTo(EXERCISE_REVIEW);
            assertThat(chat.get(EXERCISE_ID, ExerciseId.class)).isEqualTo(id);
            assertThat(((ActionResult.TextMessages) result).messages().getFirst().text())
                    .contains(Messages.EXERCISE_REMARK_UNAVAILABLE, savedType.label(), "saved item", "key");
        } else {
            assertThat(chat.getState()).isEqualTo(STUDENT_OPTIONS);
            assertThat(((ActionResult.TextWithInlineKeyboard) result).text()).isEqualTo(
                    Messages.EXERCISE_REMARK_UNAVAILABLE);
        }
        assertThat(chat.contextView()).containsEntry("selectedStudentId", STUDENT_ID);
    }

    private void assertNoSetupInteractions() {
        verifyNoInteractions(topics, validator, words, access, limiter, generate, publish, pdf, rate);
    }

    private void assertSetupReject(Chat chat, Action action) {
        assertThat(machine.applyAction(chat, action)).isEqualTo(ExerciseView.exerciseTypeUnavailable());
        assertThat(chat.getState()).isEqualTo(AWAITING_EXERCISE_TYPE);
        assertThat(chat.contextView()).containsExactlyInAnyOrderEntriesOf(
                Map.of("selectedStudentId", STUDENT_ID, "selectedStudentName", "Anna", "teacherName", "John"));
    }

    private void assertExit(Chat chat, Action action, List<List<ActionResult.InlineButton>> keyboard) {
        var response = machine.applyAction(chat, action);
        assertThat(switch (response) {
            case ActionResult.TextWithInlineKeyboard reply -> reply.keyboard();
            case ActionResult.EditMessageText edit -> edit.keyboard();
            default -> throw new AssertionError(response);
        }).isEqualTo(keyboard);
        assertThat(chat.getState()).isEqualTo(STUDENT_OPTIONS);
        assertThat(chat.contextView()).containsEntry("selectedStudentId", STUDENT_ID).doesNotContainKey("exerciseType");
    }

    private Chat chat(ChatState state, ExerciseType type) {
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(state);
        chat.put(SELECTED_STUDENT_ID, STUDENT_ID);
        chat.put(SELECTED_STUDENT_NAME, "Anna");
        chat.put(TEACHER_NAME, "John");
        if (type != null) {
            chat.put(EXERCISE_TYPE, type);
        }
        chat.put(EXERCISE_TOPIC, new CatalogTopic("present-simple"));
        chat.put(EXERCISE_THEMATIC_TOPIC, "Travel");
        chat.put(TOPIC_SEARCH_QUERY, "present");
        chat.put(TOPIC_PAGE, 1);
        chat.put(TOPIC_NODE, "present");
        chat.put(TOPIC_CANONICAL_NAME, "Reported Speech");
        chat.put(TOPIC_MATCHED_SLUG, "present-simple");
        chat.put(WORD_FILTER, "ALL");
        chat.put(SELECTION_PAGE, 1);
        chat.putStringSet(WORD_SELECTION, Set.of(WORD_ID));
        return chat;
    }
}
