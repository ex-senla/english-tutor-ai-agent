package com.hydroyura.eta.chatbot.application.config;

import com.hydroyura.eta.chatbot.application.statemachine.StateMachine;
import com.hydroyura.eta.chatbot.application.statemachine.transition.StudentOptionsTestFixture;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryStats;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.student.api.lesson.ActiveLessonSummary;
import com.hydroyura.eta.student.api.lesson.LessonId;
import com.hydroyura.eta.student.api.student.CefrLevel;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.api.student.StudentInfo;
import com.hydroyura.eta.student.api.student.StudentDetails;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import com.hydroyura.eta.teacher.api.teacher.TeacherInfo;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.ACTIVE_LESSON_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.ADMIN_SELECTED_TEACHER_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.ADMIN_SELECTED_TEACHER_NAME;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.DICTIONARY_PAGE;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_TOPIC;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_THEMATIC_TOPIC;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_TYPE;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.PENDING_STUDENT_NAME;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.REVIEW_PAGE;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_NAME;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTION_PAGE;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SUPPORT_THREAD_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.TEACHER_NAME;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.TOPIC_CANONICAL_NAME;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.TOPIC_MATCHED_SLUG;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.TOPIC_PAGE;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.TOPIC_SEARCH_QUERY;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_FILTER;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_SELECTION;
import static com.hydroyura.eta.chatbot.view.Messages.CANCELLED;
import static com.hydroyura.eta.chatbot.view.Messages.NOTHING_TO_CANCEL;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

class StateMachineCancelTest {

    private StateMachine stateMachine;

    private StateMachineTestHarness harness;

    private static final UUID STUDENT_UUID = UUID.randomUUID();

    private static final List<ChatState> EXERCISE_CANCEL_STATES = List.of(
            ChatState.AWAITING_EXERCISE_TYPE,
            ChatState.AWAITING_EXERCISE_TOPIC,
            ChatState.AWAITING_CUSTOM_TOPIC,
            ChatState.AWAITING_EXERCISE_TOPIC_CONFIRM,
            ChatState.AWAITING_EXERCISE_THEMATIC_TOPIC,
            ChatState.AWAITING_EXERCISE_WORD_SELECTION,
            ChatState.EXERCISE_REVIEW,
            ChatState.AWAITING_EXERCISE_REMARK);

    @BeforeEach
    void setUp() {
        harness = new StateMachineTestHarness();

        when(harness.studentQuery.findStudentDetails(any())).thenReturn(Optional.of(
                new StudentDetails("Anna", new DictionaryStats(0, 0, 0, 0), false, CefrLevel.B1)));

        stateMachine = harness.build(Map.of());
    }

    @Test
    void cancelShouldBeRegisteredInEveryDialogState() {
        var dialogStates = List.of(
                new Case(ChatState.AWAITING_REGISTRATION_NAME, ChatState.INITIAL),
                new Case(ChatState.AWAITING_STUDENT_NAME, ChatState.ACTIVE),
                new Case(ChatState.AWAITING_STUDENT_LEVEL, ChatState.ACTIVE),
                new Case(ChatState.AWAITING_STUDENT_LEVEL_CHANGE, ChatState.STUDENT_DETAILS),
                new Case(ChatState.AWAITING_STUDENT_DELETE, ChatState.STUDENT_DETAILS),
                new Case(ChatState.AWAITING_POS, ChatState.IN_LESSON),
                new Case(ChatState.AWAITING_TRANSLATION_CHOICE, ChatState.IN_LESSON),
                new Case(ChatState.AWAITING_MANUAL_TRANSLATION, ChatState.IN_LESSON),
                new Case(ChatState.STUDENT_SEARCH, ChatState.ACTIVE),
                new Case(ChatState.AWAITING_EXERCISE_TYPE, ChatState.STUDENT_OPTIONS),
                new Case(ChatState.AWAITING_EXERCISE_TOPIC, ChatState.STUDENT_OPTIONS),
                new Case(ChatState.AWAITING_CUSTOM_TOPIC, ChatState.STUDENT_OPTIONS),
                new Case(ChatState.AWAITING_EXERCISE_TOPIC_CONFIRM, ChatState.STUDENT_OPTIONS),
                new Case(ChatState.AWAITING_EXERCISE_THEMATIC_TOPIC, ChatState.STUDENT_OPTIONS),
                new Case(ChatState.AWAITING_EXERCISE_WORD_SELECTION, ChatState.STUDENT_OPTIONS),
                new Case(ChatState.EXERCISE_REVIEW, ChatState.STUDENT_OPTIONS),
                new Case(ChatState.AWAITING_EXERCISE_REMARK, ChatState.STUDENT_OPTIONS),
                new Case(ChatState.STUDENT_DICTIONARY, ChatState.STUDENT_OPTIONS),
                new Case(ChatState.STUDENT_REVIEW, ChatState.STUDENT_OPTIONS),
                new Case(ChatState.STUDENT_PROGRESS, ChatState.STUDENT_DETAILS),
                new Case(ChatState.STUDENT_PROGRESS_LESSON, ChatState.STUDENT_DETAILS),
                new Case(ChatState.ACCOUNT, ChatState.ACTIVE),
                new Case(ChatState.SUPPORT, ChatState.ACTIVE),
                new Case(ChatState.ADMIN_TEACHERS, ChatState.ADMIN_MENU),
                new Case(ChatState.ADMIN_TEACHER_STUDENTS, ChatState.ADMIN_MENU),
                new Case(ChatState.ADMIN_THREADS, ChatState.ADMIN_MENU),
                new Case(ChatState.ADMIN_THREAD_VIEW, ChatState.ADMIN_MENU),
                new Case(ChatState.ADMIN_FEEDBACK, ChatState.ADMIN_MENU),
                new Case(ChatState.ADMIN_MENU, ChatState.ADMIN_MENU));

        for (var dialog : dialogStates) {
            var chat = chatWithSharedKeys(dialog.from());
            var result = stateMachine.applyAction(chat, new Action.Command("/cancel"));

            assertThat(chat.getState())
                    .as("state for %s", dialog.from())
                    .isEqualTo(dialog.to());
            assertThat(textOf(result)).contains(CANCELLED);
            assertSharedKeysPreserved(chat);
        }
    }

    @Test
    void cancelFromReviewShouldClearReviewPage() {
        var chat = chatWithSharedKeys(ChatState.STUDENT_REVIEW);
        chat.put(REVIEW_PAGE, 2);

        var result = stateMachine.applyAction(chat, new Action.Command("/cancel"));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(chat.contextView()).doesNotContainKey(REVIEW_PAGE.getValue());
        assertSharedKeysPreserved(chat);
        assertThat(textOf(result)).contains(CANCELLED);
    }

    @Test
    void cancelFromDictionaryShouldClearDictionaryPage() {
        var chat = chatWithSharedKeys(ChatState.STUDENT_DICTIONARY);
        chat.put(DICTIONARY_PAGE, 2);
        chat.put(PENDING_STUDENT_NAME, "Pending");

        var result = stateMachine.applyAction(chat, new Action.Command("/cancel"));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(chat.contextView()).doesNotContainKey(DICTIONARY_PAGE.getValue());
        assertThat(chat.contextView()).containsEntry(PENDING_STUDENT_NAME.getValue(), "Pending");
        assertSharedKeysPreserved(chat);
        assertThat(textOf(result)).contains(CANCELLED);
        assertThat(textOf(result)).contains("Ученик: Anna");
        assertThat(result).isInstanceOf(ActionResult.TextWithInlineKeyboard.class);
        var labels = StudentOptionsTestFixture.keyboardOf(result).stream()
                .flatMap(List::stream)
                .map(ActionResult.InlineButton::text)
                .toList();
        assertThat(labels).contains(Buttons.DETAILS, Buttons.DICTIONARY, Buttons.EXERCISE)
                .doesNotContain("Изменить уровень", "Удалить ученика");
    }

    @Test
    void cancelFromDictionaryShouldRenderContinueLessonLabelWhenStudentHasActiveLesson() {
        stubActiveLessonForSharedStudent();
        stateMachine = harness.build(Map.of());
        var chat = chatWithSharedKeys(ChatState.STUDENT_DICTIONARY);

        var result = stateMachine.applyAction(chat, new Action.Command("/cancel"));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(StudentOptionsTestFixture.lessonButtonLabel(result)).isEqualTo(Buttons.CONTINUE_LESSON);
        assertThat(StudentOptionsTestFixture.lessonButtonCallbackData(result)).isEqualTo("action:startlesson");
    }

    @Test
    void cancelFromDictionaryShouldRenderStartLessonLabelWithoutActiveLesson() {
        when(harness.findTeacher.getStudentIds(1L)).thenReturn(Set.of(new StudentId(STUDENT_UUID)));
        when(harness.findActiveLesson.findActiveByStudentIds(any())).thenReturn(List.of());
        stateMachine = harness.build(Map.of());
        var chat = chatWithSharedKeys(ChatState.STUDENT_DICTIONARY);

        var result = stateMachine.applyAction(chat, new Action.Command("/cancel"));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(StudentOptionsTestFixture.lessonButtonLabel(result)).isEqualTo(Buttons.START_LESSON);
    }

    @Test
    void cancelFromWordSelectionShouldClearFlowKeys() {
        var chat = chatWithSharedKeys(ChatState.AWAITING_EXERCISE_WORD_SELECTION);
        chat.put(EXERCISE_TYPE, ExerciseType.FILL_IN_THE_BLANK);
        chat.put(EXERCISE_TOPIC, new CatalogTopic("present-simple"));
        chat.put(EXERCISE_THEMATIC_TOPIC, "Travel");
        chat.putStringSet(WORD_SELECTION, Set.of("8a86f6a5-85d4-4b9f-9c6b-5f0f4d0a6f6b"));
        chat.put(WORD_FILTER, "IN_PROGRESS");
        chat.put(SELECTION_PAGE, 1);

        var result = stateMachine.applyAction(chat, new Action.Command("/cancel"));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(chat.contextView()).doesNotContainKeys(EXERCISE_TYPE.getValue(), EXERCISE_TOPIC.getValue(),
                EXERCISE_THEMATIC_TOPIC.getValue(), WORD_SELECTION.getValue(), WORD_FILTER.getValue(),
                SELECTION_PAGE.getValue());
        assertSharedKeysPreserved(chat);
        assertThat(textOf(result)).contains(CANCELLED);
    }

    @Test
    void cancelFromThematicTopicShouldClearFlowKeys() {
        var chat = chatWithSharedKeys(ChatState.AWAITING_EXERCISE_THEMATIC_TOPIC);
        chat.put(EXERCISE_TYPE, ExerciseType.FILL_IN_THE_BLANK);
        chat.put(EXERCISE_TOPIC, new CatalogTopic("present-simple"));
        chat.put(EXERCISE_THEMATIC_TOPIC, "Travel");

        var result = stateMachine.applyAction(chat, new Action.Command("/cancel"));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(chat.contextView()).doesNotContainKeys(EXERCISE_TYPE.getValue(), EXERCISE_TOPIC.getValue(),
                EXERCISE_THEMATIC_TOPIC.getValue());
        assertSharedKeysPreserved(chat);
        assertThat(textOf(result)).contains(CANCELLED);
    }

    @Test
    void cancelFromTopicSelectionShouldClearTopicKeys() {
        var chat = chatWithSharedKeys(ChatState.AWAITING_EXERCISE_TOPIC);
        chat.put(EXERCISE_TYPE, ExerciseType.FILL_IN_THE_BLANK);
        chat.put(TOPIC_SEARCH_QUERY, "past");
        chat.put(TOPIC_PAGE, 1);

        var result = stateMachine.applyAction(chat, new Action.Command("/cancel"));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(chat.contextView()).doesNotContainKeys(EXERCISE_TYPE.getValue(), TOPIC_SEARCH_QUERY.getValue(),
                TOPIC_PAGE.getValue());
        assertSharedKeysPreserved(chat);
        assertThat(textOf(result)).contains(CANCELLED);
    }

    @Test
    void cancelFromTopicConfirmShouldClearValidationKeys() {
        var chat = chatWithSharedKeys(ChatState.AWAITING_EXERCISE_TOPIC_CONFIRM);
        chat.put(EXERCISE_TYPE, ExerciseType.FILL_IN_THE_BLANK);
        chat.put(TOPIC_CANONICAL_NAME, "Past Simple");
        chat.put(TOPIC_MATCHED_SLUG, "past-simple");

        var result = stateMachine.applyAction(chat, new Action.Command("/cancel"));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(chat.contextView()).doesNotContainKeys(EXERCISE_TYPE.getValue(), TOPIC_CANONICAL_NAME.getValue(),
                TOPIC_MATCHED_SLUG.getValue());
        assertSharedKeysPreserved(chat);
        assertThat(textOf(result)).contains(CANCELLED);
    }

    @Test
    void cancelShouldReturnNothingToCancelInIdleStates() {
        var idleStates = List.of(
                ChatState.INITIAL,
                ChatState.ACTIVE,
                ChatState.STUDENTS_LIST,
                ChatState.STUDENT_OPTIONS,
                ChatState.STUDENT_DETAILS,
                ChatState.IN_LESSON);

        for (var state : idleStates) {
            var chat = chatWithSharedKeys(state);
            var contextBefore = chat.contextView();
            var result = stateMachine.applyAction(chat, new Action.Command("/cancel"));

            assertThat(chat.getState()).as("state for %s", state).isEqualTo(state);
            assertThat(chat.contextView()).as("context for %s", state).isEqualTo(contextBefore);
            assertThat(textOf(result)).isEqualTo(NOTHING_TO_CANCEL);
        }
    }

    @Test
    void cancelInActiveShouldBeNoOpForAdminAndTeacherAfterViewingTeacher() {
        var teacherId = TeacherId.generate();
        when(harness.findTeacher.findByTelegramChatId(any())).thenReturn(Optional.of(teacherId));
        when(harness.teacherDirectory.findById(teacherId)).thenReturn(Optional.of(
                new TeacherInfo(teacherId, "Admin", true)));
        stateMachine = harness.build(Map.of());

        for (var admin : List.of(false, true)) {
            when(harness.teacherDirectory.findById(teacherId)).thenReturn(Optional.of(
                    new TeacherInfo(teacherId, "Admin", admin)));
            var chat = chatWithSharedKeys(ChatState.ACTIVE);
            chat.put(ADMIN_SELECTED_TEACHER_ID, "teacher-b");
            chat.put(ADMIN_SELECTED_TEACHER_NAME, "TeacherB");
            var contextBefore = chat.contextView();

            var result = stateMachine.applyAction(chat, new Action.Command("/cancel"));

            assertThat(chat.getState()).as("state for admin=%s", admin).isEqualTo(ChatState.ACTIVE);
            assertThat(chat.contextView()).isEqualTo(contextBefore);
            assertThat(textOf(result)).isEqualTo(NOTHING_TO_CANCEL);
        }
    }

    @Test
    void cancelShouldClearSupportAndAdminSelectionKeys() {
        var supportChat = chatWithSharedKeys(ChatState.SUPPORT);
        supportChat.put(SUPPORT_THREAD_ID, "thread-1");

        stateMachine.applyAction(supportChat, new Action.Command("/cancel"));

        assertThat(supportChat.getState()).isEqualTo(ChatState.ACTIVE);
        assertThat(supportChat.contextView()).doesNotContainKey(SUPPORT_THREAD_ID.getValue());

        for (var state : List.of(ChatState.ADMIN_TEACHERS, ChatState.ADMIN_TEACHER_STUDENTS,
                ChatState.ADMIN_THREADS, ChatState.ADMIN_THREAD_VIEW, ChatState.ADMIN_MENU,
                ChatState.ADMIN_FEEDBACK)) {
            var chat = chatWithSharedKeys(state);
            chat.put(ADMIN_SELECTED_TEACHER_ID, "teacher-1");
            chat.put(ADMIN_SELECTED_TEACHER_NAME, "Teacher");
            chat.put(SUPPORT_THREAD_ID, "thread-1");

            stateMachine.applyAction(chat, new Action.Command("/cancel"));

            assertThat(chat.getState()).as("state for %s", state).isEqualTo(ChatState.ADMIN_MENU);
            assertThat(chat.contextView()).doesNotContainKeys(ADMIN_SELECTED_TEACHER_ID.getValue(),
                    ADMIN_SELECTED_TEACHER_NAME.getValue(), SUPPORT_THREAD_ID.getValue());
        }
    }

    @Test
    void cancelFromExerciseStatesShouldRenderContinueLessonLabelWhenStudentHasActiveLesson() {
        stubActiveLessonForSharedStudent();
        stateMachine = harness.build(Map.of());

        for (var state : EXERCISE_CANCEL_STATES) {
            var chat = chatWithSharedKeys(state);
            var result = stateMachine.applyAction(chat, new Action.Command("/cancel"));

            assertThat(chat.getState()).as("state for %s", state).isEqualTo(ChatState.STUDENT_OPTIONS);
            assertThat(textOf(result)).as("text for %s", state).contains(CANCELLED);
            assertThat(StudentOptionsTestFixture.lessonButtonLabel(result)).as("label for %s", state)
                    .isEqualTo(Buttons.CONTINUE_LESSON);
            assertThat(StudentOptionsTestFixture.lessonButtonCallbackData(result)).as("callback for %s", state)
                    .isEqualTo("action:startlesson");
            assertSharedKeysPreserved(chat);
        }
    }

    @Test
    void cancelFromExerciseStatesShouldRenderStartLessonLabelWithoutActiveLesson() {
        when(harness.findTeacher.getStudentIds(1L)).thenReturn(Set.of(new StudentId(STUDENT_UUID)));
        when(harness.findActiveLesson.findActiveByStudentIds(any())).thenReturn(List.of());
        stateMachine = harness.build(Map.of());

        for (var state : EXERCISE_CANCEL_STATES) {
            var chat = chatWithSharedKeys(state);
            var result = stateMachine.applyAction(chat, new Action.Command("/cancel"));

            assertThat(chat.getState()).as("state for %s", state).isEqualTo(ChatState.STUDENT_OPTIONS);
            assertThat(StudentOptionsTestFixture.lessonButtonLabel(result)).as("label for %s", state)
                    .isEqualTo(Buttons.START_LESSON);
        }
    }

    @Test
    void cancelFromExerciseShouldRenderStartLessonLabelWithoutSelectedStudentId() {
        stateMachine = harness.build(Map.of());
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.AWAITING_EXERCISE_TYPE);

        var result = stateMachine.applyAction(chat, new Action.Command("/cancel"));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(textOf(result)).contains(CANCELLED);
        assertThat(StudentOptionsTestFixture.lessonButtonLabel(result)).isEqualTo(Buttons.START_LESSON);
    }

    @Test
    void cancelFromExerciseShouldRenderStartLessonLabelWithInvalidSelectedStudentId() {
        stateMachine = harness.build(Map.of());
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.AWAITING_EXERCISE_TYPE);
        chat.put(SELECTED_STUDENT_ID, "not-a-uuid");

        var result = stateMachine.applyAction(chat, new Action.Command("/cancel"));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(StudentOptionsTestFixture.lessonButtonLabel(result)).isEqualTo(Buttons.START_LESSON);
    }

    @Test
    void cancelFromExerciseShouldRenderStartLessonLabelWithUnexpectedContextType() {
        stateMachine = harness.build(Map.of());
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.AWAITING_EXERCISE_TYPE);
        chat.restoreContext(Map.of(SELECTED_STUDENT_ID.getValue(), 42));

        var result = stateMachine.applyAction(chat, new Action.Command("/cancel"));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(StudentOptionsTestFixture.lessonButtonLabel(result)).isEqualTo(Buttons.START_LESSON);
        assertThat(chat.contextView()).containsEntry(SELECTED_STUDENT_ID.getValue(), 42);
    }

    private void stubActiveLessonForSharedStudent() {
        var studentId = new StudentId(STUDENT_UUID);
        when(harness.findTeacher.getStudentIds(1L)).thenReturn(Set.of(studentId));
        when(harness.findActiveLesson.findActiveByStudentIds(any())).thenReturn(List.of(
                new ActiveLessonSummary(LessonId.generate(), studentId, Instant.parse("2026-01-01T10:00:00Z"))));
        when(harness.studentQuery.findStudentsByIds(any())).thenReturn(List.of(new StudentInfo(studentId, "Anna")));
    }

    private Chat chatWithSharedKeys(ChatState state) {
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(state);
        chat.put(SELECTED_STUDENT_ID, STUDENT_UUID.toString());
        chat.put(SELECTED_STUDENT_NAME, "Anna");
        chat.put(ACTIVE_LESSON_ID, "lesson");
        chat.put(TEACHER_NAME, "Teacher");
        return chat;
    }

    private void assertSharedKeysPreserved(Chat chat) {
        assertThat(chat.contextView()).containsKeys(SELECTED_STUDENT_ID.getValue(), SELECTED_STUDENT_NAME.getValue(),
                ACTIVE_LESSON_ID.getValue(), TEACHER_NAME.getValue());
    }

    private String textOf(ActionResult result) {
        return switch (result) {
            case ActionResult.TextResponse(var text, var cleanup) -> text;
            case ActionResult.TextWithReplyKeyboard(var text, var keyboard, var cleanupMessageId) -> text;
            case ActionResult.TextWithInlineKeyboard(var text, var keyboard, var cleanupMessageId) -> text;
            default -> "";
        };
    }

    private record Case(ChatState from, ChatState to) {
    }
}
