package com.hydroyura.eta.chatbot.view;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.exercise.TopicSelectionView;
import com.hydroyura.eta.chatbot.view.lesson.LessonView;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import static com.hydroyura.eta.chatbot.view.Messages.ACCOUNT_HINT;
import static com.hydroyura.eta.chatbot.view.Messages.ADMIN_FEEDBACK_HINT;
import static com.hydroyura.eta.chatbot.view.Messages.ADMIN_MENU_HINT;
import static com.hydroyura.eta.chatbot.view.Messages.ADMIN_TEACHERS_HINT;
import static com.hydroyura.eta.chatbot.view.Messages.ADMIN_TEACHER_STUDENTS_HINT;
import static com.hydroyura.eta.chatbot.view.Messages.ADMIN_THREADS_HINT;
import static com.hydroyura.eta.chatbot.view.Messages.ADMIN_THREAD_VIEW_HINT;
import static com.hydroyura.eta.chatbot.view.Messages.CHOOSE_EXERCISE_TYPE;
import static com.hydroyura.eta.chatbot.view.Messages.CHOOSE_LEVEL;
import static com.hydroyura.eta.chatbot.view.Messages.CHOOSE_NEW_LEVEL;
import static com.hydroyura.eta.chatbot.view.Messages.CHOOSE_POS;
import static com.hydroyura.eta.chatbot.view.Messages.CHOOSE_STUDENT;
import static com.hydroyura.eta.chatbot.view.Messages.ENTER_STUDENT_NAME;
import static com.hydroyura.eta.chatbot.view.Messages.ENTER_YOUR_NAME;
import static com.hydroyura.eta.chatbot.view.Messages.LESSON_INSTRUCTION;
import static com.hydroyura.eta.chatbot.view.Messages.SEARCH_PROMPT;
import static com.hydroyura.eta.chatbot.view.Messages.SUPPORT_HINT;
import static com.hydroyura.eta.chatbot.view.Messages.TOPIC_SELECTION;
import static com.hydroyura.eta.chatbot.view.Messages.TOPIC_SELF_INPUT;
import static com.hydroyura.eta.chatbot.view.Messages.TRANSLATION_PROMPT;
import static com.hydroyura.eta.chatbot.view.Messages.UNKNOWN_COMMAND;
import static com.hydroyura.eta.chatbot.view.Messages.USE_BUTTONS_BELOW;
import static com.hydroyura.eta.chatbot.view.Messages.WELCOME;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DefaultResponsesGoldenTest {

    private final Map<ChatState, ActionResult> responses = new DefaultResponsesConfig().defaultResponses();

    @ParameterizedTest(name = "{0}")
    @MethodSource("goldenCases")
    void shouldContainByteForByteGoldenValue(ChatState state, ActionResult expected) {
        assertThat(responses.get(state)).isEqualTo(expected);
    }

    @Test
    void shouldCoverEveryChatState() {
        assertThat(responses.keySet()).isEqualTo(EnumSet.allOf(ChatState.class));
        assertThat(responses).hasSize(ChatState.values().length);
        assertThat(goldenCases()).hasSize(ChatState.values().length);
    }

    @Test
    void teacherStudentsHintShouldNotMentionActingOnBehalfOfTeacher() {
        var result = responses.get(ChatState.ADMIN_TEACHER_STUDENTS);

        assertThat(result).isInstanceOfSatisfying(ActionResult.TextResponse.class, response -> assertThat(response
                .text())
                .isEqualTo(ADMIN_TEACHER_STUDENTS_HINT)
                .contains("🔙 Назад")
                .doesNotContain("от имени", "имперсон"));
    }

    @Test
    void shouldBeUnmodifiable() {
        assertThatThrownBy(() -> responses.put(ChatState.ACTIVE, new ActionResult.TextResponse("x")))
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> responses.remove(ChatState.ACTIVE))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void requireCompleteShouldFailOnMissingEntry() {
        assertThatThrownBy(() -> DefaultResponsesConfig.requireComplete(Map.of()))
                .isInstanceOf(IllegalStateException.class);

        var missingOne = new EnumMap<ChatState, ActionResult>(responses);
        missingOne.remove(ChatState.ACTIVE);

        assertThatThrownBy(() -> DefaultResponsesConfig.requireComplete(missingOne))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void requireCompleteShouldPassOnFullMap() {
        assertThatCode(() -> DefaultResponsesConfig.requireComplete(new EnumMap<>(responses)))
                .doesNotThrowAnyException();
    }

    static Stream<Arguments> goldenCases() {
        return Stream.of(
                text(ChatState.INITIAL, WELCOME),
                text(ChatState.AWAITING_REGISTRATION_NAME, ENTER_YOUR_NAME),
                text(ChatState.ACTIVE, UNKNOWN_COMMAND),
                text(ChatState.AWAITING_STUDENT_NAME, ENTER_STUDENT_NAME),
                text(ChatState.AWAITING_STUDENT_LEVEL, CHOOSE_LEVEL),
                text(ChatState.STUDENTS_LIST, CHOOSE_STUDENT),
                text(ChatState.STUDENT_OPTIONS, USE_BUTTONS_BELOW),
                text(ChatState.STUDENT_DETAILS, USE_BUTTONS_BELOW),
                text(ChatState.AWAITING_STUDENT_LEVEL_CHANGE, CHOOSE_NEW_LEVEL),
                text(ChatState.AWAITING_STUDENT_DELETE, USE_BUTTONS_BELOW),
                Arguments.of(ChatState.IN_LESSON, LessonView.lessonKeyboard(LESSON_INSTRUCTION)),
                text(ChatState.AWAITING_POS, CHOOSE_POS),
                text(ChatState.AWAITING_TRANSLATION_CHOICE, USE_BUTTONS_BELOW),
                text(ChatState.AWAITING_MANUAL_TRANSLATION, TRANSLATION_PROMPT),
                text(ChatState.AWAITING_DEDUP, USE_BUTTONS_BELOW),
                text(ChatState.STUDENT_SEARCH, SEARCH_PROMPT),
                text(ChatState.AWAITING_EXERCISE_TYPE, CHOOSE_EXERCISE_TYPE),
                text(ChatState.AWAITING_EXERCISE_TOPIC, TOPIC_SELECTION),
                text(ChatState.AWAITING_CUSTOM_TOPIC, TOPIC_SELF_INPUT),
                text(ChatState.AWAITING_EXERCISE_TOPIC_CONFIRM, USE_BUTTONS_BELOW),
                Arguments.of(ChatState.AWAITING_EXERCISE_THEMATIC_TOPIC, TopicSelectionView.thematicPromptFresh()),
                text(ChatState.AWAITING_EXERCISE_WORD_SELECTION, USE_BUTTONS_BELOW),
                text(ChatState.EXERCISE_REVIEW, USE_BUTTONS_BELOW),
                text(ChatState.AWAITING_EXERCISE_REMARK, USE_BUTTONS_BELOW),
                text(ChatState.STUDENT_DICTIONARY, USE_BUTTONS_BELOW),
                text(ChatState.STUDENT_REVIEW, USE_BUTTONS_BELOW),
                text(ChatState.ACCOUNT, ACCOUNT_HINT),
                text(ChatState.SUPPORT, SUPPORT_HINT),
                text(ChatState.ADMIN_MENU, ADMIN_MENU_HINT),
                text(ChatState.ADMIN_TEACHERS, ADMIN_TEACHERS_HINT),
                text(ChatState.ADMIN_TEACHER_STUDENTS, ADMIN_TEACHER_STUDENTS_HINT),
                text(ChatState.ADMIN_THREADS, ADMIN_THREADS_HINT),
                text(ChatState.ADMIN_THREAD_VIEW, ADMIN_THREAD_VIEW_HINT),
                text(ChatState.ADMIN_FEEDBACK, ADMIN_FEEDBACK_HINT),
                text(ChatState.STUDENT_PROGRESS, USE_BUTTONS_BELOW),
                text(ChatState.STUDENT_PROGRESS_LESSON, USE_BUTTONS_BELOW));
    }

    private static Arguments text(ChatState state, String message) {
        return Arguments.of(state, new ActionResult.TextResponse(message));
    }
}
