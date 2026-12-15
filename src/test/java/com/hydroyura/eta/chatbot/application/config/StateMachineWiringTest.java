package com.hydroyura.eta.chatbot.application.config;

import com.hydroyura.eta.chatbot.application.statemachine.StateMachine;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryStats;
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.CustomTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseDto;
import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.domain.exercise.ExerciseStatus;
import com.hydroyura.eta.generator.api.document.PdfDocument;
import com.hydroyura.eta.student.api.student.CefrLevel;
import com.hydroyura.eta.student.api.student.StudentDetails;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.api.student.StudentInfo;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import com.hydroyura.eta.teacher.api.teacher.TeacherInfo;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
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
                ExerciseType.FILL_IN_THE_BLANK, new CustomTopic("Animals"), null, "content", List.of("answer"),
                List.of(), ExerciseStatus.GENERATED));
        when(harness.generateDictionaryPdf.execute(any()))
                .thenReturn(new PdfDocument("dictionary_test.pdf", new byte[]{1}));

        var defaultResponses = Map.<ChatState, ActionResult>of(
                ChatState.STUDENT_DICTIONARY, sentinel(),
                ChatState.AWAITING_EXERCISE_WORD_SELECTION, sentinel(),
                ChatState.STUDENT_OPTIONS, sentinel());

        stateMachine = harness.build(defaultResponses);
    }

    @Test
    void dictionaryCallbacksShouldBeWired() {
        var uuid = UUID.randomUUID().toString();
        assertNotDefault(ChatState.STUDENT_DICTIONARY, Action.callback("wdpg" + ":" + "prev", 1));
        assertNotDefault(ChatState.STUDENT_DICTIONARY, Action.callback("wdpg" + ":" + "next", 1));
        assertNotDefault(ChatState.STUDENT_DICTIONARY, Action.callback("wdpdf", 1));
        assertNotDefault(ChatState.STUDENT_DICTIONARY, Action.callback("wdreset" + ":" + uuid, 1));
        assertNotDefault(ChatState.STUDENT_DICTIONARY, Action.callback("wdback", 1));
    }

    @Test
    void wordSelectionCallbacksShouldBeWired() {
        var uuid = UUID.randomUUID().toString();
        assertNotDefault(ChatState.AWAITING_EXERCISE_WORD_SELECTION, Action.callback("exword" + ":" + uuid, 1));
        assertNotDefault(ChatState.AWAITING_EXERCISE_WORD_SELECTION, Action.callback("exfilter" + ":" + "all", 1));
        assertNotDefault(ChatState.AWAITING_EXERCISE_WORD_SELECTION, Action.callback("expg" + ":" + "prev", 1));
        assertNotDefault(ChatState.AWAITING_EXERCISE_WORD_SELECTION, Action.callback("expg" + ":" + "next", 1));
        assertNotDefault(ChatState.AWAITING_EXERCISE_WORD_SELECTION, Action.callback("exdone", 1));
        assertNotDefault(ChatState.AWAITING_EXERCISE_WORD_SELECTION, Action.callback("excont", 1));
        assertNotDefault(ChatState.AWAITING_EXERCISE_WORD_SELECTION, Action.callback("exback", 1));
        assertNotDefault(ChatState.AWAITING_EXERCISE_WORD_SELECTION, Action.callback("exselback", 1));
    }

    @Test
    void topicCallbacksShouldBeWired() {
        assertNotDefault(ChatState.AWAITING_EXERCISE_TOPIC, Action.callback("topicnav" + ":" + "present", 1));
        assertNotDefault(ChatState.AWAITING_EXERCISE_TOPIC, Action.callback("topic" + ":" + "present-simple", 1));
        assertNotDefault(ChatState.AWAITING_EXERCISE_TOPIC, Action.callback("topicsearch", 1));
        assertNotDefault(ChatState.AWAITING_EXERCISE_TOPIC, Action.callback("topicself", 1));
        assertNotDefault(ChatState.AWAITING_EXERCISE_TOPIC, Action.callback("topicpg" + ":" + "next", 1));
        assertNotDefault(ChatState.AWAITING_CUSTOM_TOPIC, Action.callback("topicconfirm" + ":" + "back", 1));
        assertNotDefault(ChatState.AWAITING_EXERCISE_TOPIC_CONFIRM, Action.callback("topicconfirm" + ":" + "use", 1));
        assertNotDefault(ChatState.AWAITING_EXERCISE_TOPIC_CONFIRM, Action.callback("topiccatalog" + ":"
                + "past-simple", 1));
    }

    @Test
    void thematicTopicShouldBeWired() {
        assertNotDefault(ChatState.AWAITING_EXERCISE_THEMATIC_TOPIC, Action.callback("topicskip", 1));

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
        assertNotDefault(ChatState.STUDENT_OPTIONS, Action.callback("action" + ":" + "dictionary", 1));
    }

    @Test
    void studentDeleteCallbacksShouldBeWired() {
        assertNotDefault(ChatState.STUDENT_DETAILS, Action.callback("studentdel", 1));
        assertNotDefault(ChatState.AWAITING_STUDENT_DELETE, Action.callback("studentdelok", 1));
        assertNotDefault(ChatState.AWAITING_STUDENT_DELETE, Action.callback("back" + ":" + "main", 1));
    }

    @Test
    void mainMenuCallbacksShouldBeWired() {
        var studentId = StudentId.generate();
        when(harness.teacherDirectory.findById(any())).thenReturn(Optional.of(
                new TeacherInfo(TeacherId.generate(), "Иван", false)));
        when(harness.findTeacher.getStudentIds(any())).thenReturn(Set.of(studentId));
        when(harness.studentQuery.findStudentsByIds(any())).thenReturn(
                List.of(new StudentInfo(studentId, "Анна")));

        assertThat(stateMachine.hasCallback(ChatState.ACTIVE, "mainmenu")).isTrue();

        var listChat = activeChat();
        var listResult = stateMachine.applyAction(listChat, Action.callback("mainmenu:list", 1));
        assertThat(listChat.getState()).isEqualTo(ChatState.STUDENTS_LIST);
        assertThat(textOf(listResult)).isNotBlank().isNotEqualTo("Неизвестная команда. /help — список команд")
                .isNotEqualTo(SENTINEL);

        var newChat = activeChat();
        var newResult = stateMachine.applyAction(newChat, Action.callback("mainmenu:new", 1));
        assertThat(newChat.getState()).isEqualTo(ChatState.AWAITING_STUDENT_NAME);
        assertThat(textOf(newResult)).isEqualTo("Введите имя нового ученика");

        var findChat = activeChat();
        var findResult = stateMachine.applyAction(findChat, Action.callback("mainmenu:find", 1));
        assertThat(findChat.getState()).isEqualTo(ChatState.STUDENT_SEARCH);
        assertThat(textOf(findResult)).isEqualTo("🔍 Введите фрагмент имени ученика");

        var accountChat = activeChat();
        var accountResult = stateMachine.applyAction(accountChat, Action.callback("mainmenu:account", 1));
        assertThat(accountChat.getState()).isEqualTo(ChatState.ACCOUNT);
        assertThat(textOf(accountResult)).contains("Иван").isNotEqualTo("Неизвестная команда. /help — список команд");
    }

    private Chat activeChat() {
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.ACTIVE);
        return chat;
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

        assertThat(stateMachine.hasCallback(state, callback.prefix()))
                .as("callback prefix %s from %s should be registered", callback.prefix(), state)
                .isTrue();

        var result = stateMachine.applyAction(chat, callback);

        assertThat(textOf(result))
                .as("callback %s:%s from %s should be wired", callback.prefix(), callback.payload(), state)
                .isNotEqualTo(SENTINEL);
    }

    private ActionResult sentinel() {
        return new ActionResult.TextResponse(SENTINEL);
    }

    private String textOf(ActionResult result) {
        return switch (result) {
            case ActionResult.TextResponse(var text, var cleanup) -> text;
            case ActionResult.EditMessageText(var messageId, var text, var keyboard) -> text;
            case ActionResult.TextWithInlineKeyboard(var text, var keyboard, var cleanupMessageId) -> text;
            case ActionResult.TextWithReplyKeyboard(var text, var keyboard, var cleanupMessageId) -> text;
            default -> "";
        };
    }
}
