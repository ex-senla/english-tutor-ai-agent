package com.hydroyura.eta.chatbot.application.config;

import com.hydroyura.eta.chatbot.application.statemachine.StateMachine;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.student.api.lesson.ActiveLessonSummary;
import com.hydroyura.eta.student.api.lesson.LessonId;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.api.student.StudentInfo;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StartCommandResetTest {

    private StateMachineTestHarness harness;

    private StateMachine stateMachine;

    @BeforeEach
    void setUp() {
        harness = new StateMachineTestHarness();
        stateMachine = harness.build(Map.of());
    }

    @Test
    void startShouldResetToActiveFromStuckStates() {
        var stuckStates = List.of(
                ChatState.STUDENTS_LIST,
                ChatState.STUDENT_OPTIONS,
                ChatState.IN_LESSON,
                ChatState.AWAITING_STUDENT_NAME,
                ChatState.STUDENT_DETAILS);

        for (var state : stuckStates) {
            var chat = Chat.ofDefaults(new ChatId(1L));
            chat.updateState(state);

            var result = stateMachine.applyAction(chat, new Action.Command("/start"));

            assertThat(chat.getState()).as("state after /start from %s", state).isEqualTo(ChatState.ACTIVE);
            assertThat(result).isInstanceOf(ActionResult.TextWithInlineKeyboard.class);
            assertThat(textOf(result)).contains("Главное меню");
        }
    }

    @Test
    void startWithActiveLessonShouldShowInlineBlockWithStudentName() {
        var studentId = StudentId.generate();
        var lessonId = LessonId.generate();
        when(harness.findTeacher.getStudentIds(any())).thenReturn(Set.of(studentId));
        when(harness.findActiveLesson.findActiveByStudentIds(any())).thenReturn(List.of(
                new ActiveLessonSummary(lessonId, studentId, Instant.parse("2026-01-01T10:00:00Z"))));
        when(harness.studentQuery.findStudentsByIds(any())).thenReturn(List.of(
                new StudentInfo(studentId, "Анна")));
        stateMachine = harness.build(Map.of());

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.IN_LESSON);

        var result = stateMachine.applyAction(chat, new Action.Command("/start"));

        assertThat(chat.getState()).isEqualTo(ChatState.ACTIVE);
        assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithInlineKeyboard.class, inline -> {
            assertThat(inline.text()).contains("Главное меню").contains("▶️ Идёт урок: Анна");
            assertThat(inline.keyboard()).hasSize(3);
            assertThat(inline.keyboard().get(0)).extracting(ActionResult.InlineButton::callbackData)
                    .containsExactly("lesson:resume:" + lessonId.value(), "lesson:finish:" + lessonId.value());
            assertThat(inline.keyboard().get(1)).extracting(ActionResult.InlineButton::callbackData)
                    .containsExactly("mainmenu:list", "mainmenu:new");
            assertThat(inline.keyboard().get(2)).extracting(ActionResult.InlineButton::callbackData)
                    .containsExactly("mainmenu:find", "mainmenu:account");
        });
        verify(harness.endLesson, never()).execute(any());
        verify(harness.startLesson, never()).execute(any());
    }

    @Test
    void startFromInitialShouldStayInitial() {
        var chat = Chat.ofDefaults(new ChatId(1L));

        var result = stateMachine.applyAction(chat, new Action.Command("/start"));

        assertThat(chat.getState()).isEqualTo(ChatState.INITIAL);
        assertThat(textOf(result)).isEqualTo(Messages.WELCOME);
    }

    private String textOf(ActionResult result) {
        return switch (result) {
            case ActionResult.TextResponse(var text, var cleanup) -> text;
            case ActionResult.TextWithReplyKeyboard(var text, var keyboard, var cleanupMessageId) -> text;
            case ActionResult.TextWithInlineKeyboard(var text, var keyboard, var cleanupMessageId) -> text;
            case ActionResult.EditMessageText(var messageId, var text, var keyboard) -> text;
            default -> "";
        };
    }
}
