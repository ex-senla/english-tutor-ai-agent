package com.hydroyura.eta.chatbot.application.config;

import com.hydroyura.eta.chatbot.application.statemachine.StateMachine;
import com.hydroyura.eta.chatbot.application.statemachine.handler.Handler;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryStats;
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseDto;
import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.domain.exercise.ExerciseStatus;
import com.hydroyura.eta.generator.api.document.ExercisePdfBundle;
import com.hydroyura.eta.generator.api.document.ExercisePdfDocument;
import com.hydroyura.eta.student.api.student.CefrLevel;
import com.hydroyura.eta.student.api.student.StudentDetails;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_TOPIC;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_TYPE;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_NAME;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTION_PAGE;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_FILTER;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_SELECTION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

class StateMachineWiringTest {

    private static final String SENTINEL = "__DEFAULT__";

    private StateMachine stateMachine;

    private StateMachineTestHarness harness;

    @BeforeEach
    void setUp() {
        harness = new StateMachineTestHarness();

        when(harness.studentQuery.getDictionaryId(any())).thenReturn(Optional.of(DictionaryId.generate()));
        when(harness.studentQuery.getCefrLevel(any())).thenReturn(Optional.of(CefrLevel.B1));
        when(harness.studentQuery.findStudentDetails(any())).thenReturn(Optional.of(
                new StudentDetails("Anna", new DictionaryStats(0, 0, 0, 0), false, CefrLevel.B1)));
        when(harness.findWords.findByDictionaryId(any())).thenReturn(java.util.Set.of());
        when(harness.findWords.findByDictionaryIdAndWordIds(any(), any())).thenReturn(java.util.Set.of());
        when(harness.generateExercise.execute(any())).thenReturn(new ExerciseDto(ExerciseId.generate(),
                ExerciseType.FILL_IN_THE_BLANK, "Animals", null, "content", List.of("answer"), List.of(),
                ExerciseStatus.GENERATED));
        when(harness.generateExercisePdf.execute(any())).thenReturn(new ExercisePdfBundle(
                new ExercisePdfDocument("exercise_animals.pdf", new byte[]{1}),
                new ExercisePdfDocument("answers_animals.pdf", new byte[]{2})));

        var handlers = Map.<ChatState, Handler>of(
                ChatState.STUDENT_DICTIONARY, sentinelHandler(),
                ChatState.AWAITING_EXERCISE_WORD_SELECTION, sentinelHandler(),
                ChatState.STUDENT_OPTIONS, sentinelHandler());

        stateMachine = harness.build(handlers);
    }

    @Test
    void dictionaryCallbacksShouldBeWired() {
        var uuid = UUID.randomUUID().toString();
        assertNotDefault(ChatState.STUDENT_DICTIONARY, new Action.Callback("wdpg", "prev", 1));
        assertNotDefault(ChatState.STUDENT_DICTIONARY, new Action.Callback("wdpg", "next", 1));
        assertNotDefault(ChatState.STUDENT_DICTIONARY, new Action.Callback("wdreset", uuid, 1));
        assertNotDefault(ChatState.STUDENT_DICTIONARY, new Action.Callback("wdback", "", 1));
    }

    @Test
    void wordSelectionCallbacksShouldBeWired() {
        var uuid = UUID.randomUUID().toString();
        assertNotDefault(ChatState.AWAITING_EXERCISE_WORD_SELECTION, new Action.Callback("exword", uuid, 1));
        assertNotDefault(ChatState.AWAITING_EXERCISE_WORD_SELECTION, new Action.Callback("exfilter", "all", 1));
        assertNotDefault(ChatState.AWAITING_EXERCISE_WORD_SELECTION, new Action.Callback("expg", "prev", 1));
        assertNotDefault(ChatState.AWAITING_EXERCISE_WORD_SELECTION, new Action.Callback("expg", "next", 1));
        assertNotDefault(ChatState.AWAITING_EXERCISE_WORD_SELECTION, new Action.Callback("exdone", "", 1));
        assertNotDefault(ChatState.AWAITING_EXERCISE_WORD_SELECTION, new Action.Callback("excont", "", 1));
        assertNotDefault(ChatState.AWAITING_EXERCISE_WORD_SELECTION, new Action.Callback("exback", "", 1));
        assertNotDefault(ChatState.AWAITING_EXERCISE_WORD_SELECTION, new Action.Callback("exselback", "", 1));
    }

    @Test
    void topicCallbacksShouldBeWired() {
        assertNotDefault(ChatState.AWAITING_EXERCISE_TOPIC, new Action.Callback("topicnav", "present", 1));
        assertNotDefault(ChatState.AWAITING_EXERCISE_TOPIC, new Action.Callback("topic", "present-simple", 1));
        assertNotDefault(ChatState.AWAITING_EXERCISE_TOPIC, new Action.Callback("topicsearch", "", 1));
        assertNotDefault(ChatState.AWAITING_EXERCISE_TOPIC, new Action.Callback("topicself", "", 1));
        assertNotDefault(ChatState.AWAITING_EXERCISE_TOPIC, new Action.Callback("topicpg", "next", 1));
        assertNotDefault(ChatState.AWAITING_CUSTOM_TOPIC, new Action.Callback("topicconfirm", "back", 1));
        assertNotDefault(ChatState.AWAITING_EXERCISE_TOPIC_CONFIRM, new Action.Callback("topicconfirm", "use", 1));
        assertNotDefault(ChatState.AWAITING_EXERCISE_TOPIC_CONFIRM, new Action.Callback("topiccatalog", "past-simple",
                1));
    }

    @Test
    void thematicTopicShouldBeWired() {
        assertNotDefault(ChatState.AWAITING_EXERCISE_THEMATIC_TOPIC, new Action.Callback("topicskip", "", 1));

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.AWAITING_EXERCISE_THEMATIC_TOPIC);
        chat.put(SELECTED_STUDENT_ID, UUID.randomUUID().toString());
        chat.put(SELECTED_STUDENT_NAME, "Anna");
        chat.put(EXERCISE_TOPIC, new CatalogTopic("present-simple"));

        var result = stateMachine.applyAction(chat, new Action.Input("Travel"));

        assertThat(textOf(result)).isNotEqualTo(SENTINEL);
    }

    @Test
    void dictionaryActionShouldBeWiredFromStudentOptions() {
        assertNotDefault(ChatState.STUDENT_OPTIONS, new Action.Callback("action", "dictionary", 1));
    }

    @Test
    void studentDeleteCallbacksShouldBeWired() {
        assertNotDefault(ChatState.STUDENT_DETAILS, new Action.Callback("studentdel", "", 1));
        assertNotDefault(ChatState.AWAITING_STUDENT_DELETE, new Action.Callback("studentdelok", "", 1));
        assertNotDefault(ChatState.AWAITING_STUDENT_DELETE, new Action.Callback("back", "main", 1));
    }

    private void assertNotDefault(ChatState state, Action.Callback callback) {
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(state);
        chat.put(SELECTED_STUDENT_ID, UUID.randomUUID().toString());
        chat.put(SELECTED_STUDENT_NAME, "Anna");

        if (state == ChatState.AWAITING_EXERCISE_WORD_SELECTION) {
            chat.put(EXERCISE_TYPE, ExerciseType.FILL_IN_THE_BLANK);
            chat.put(EXERCISE_TOPIC, new CatalogTopic("present-simple"));
            chat.putStringSet(WORD_SELECTION, java.util.Set.of());
            chat.put(WORD_FILTER, "ALL");
            chat.put(SELECTION_PAGE, 0);
        }

        var result = stateMachine.applyAction(chat, callback);

        assertThat(textOf(result))
                .as("callback %s:%s from %s should be wired", callback.prefix(), callback.payload(), state)
                .isNotEqualTo(SENTINEL);
    }

    private Handler sentinelHandler() {
        return new Handler() {

            @Override
            public ActionResult handle(Chat chat) {
                return new ActionResult.TextResponse(SENTINEL);
            }

            @Override
            public ChatState getChatState() {
                return ChatState.STUDENT_DICTIONARY;
            }
        };
    }

    private String textOf(ActionResult result) {
        return switch (result) {
            case ActionResult.TextResponse(var text) -> text;
            case ActionResult.EditMessageText(var messageId, var text, var keyboard) -> text;
            case ActionResult.TextWithInlineKeyboard(var text, var keyboard) -> text;
            case ActionResult.TextWithReplyKeyboard(var text, var keyboard, var cleanupMessageId) -> text;
            default -> "";
        };
    }
}
