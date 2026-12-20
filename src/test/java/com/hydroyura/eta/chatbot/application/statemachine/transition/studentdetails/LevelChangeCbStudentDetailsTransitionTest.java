package com.hydroyura.eta.chatbot.application.statemachine.transition.studentdetails;

import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.student.api.student.CefrLevel;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.api.student.StudentQuery;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_NAME;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class LevelChangeCbStudentDetailsTransitionTest {

    private static final int MESSAGE_ID = 42;

    @Test
    void shouldMarkCurrentLevelAndMoveToLevelChangeState() {
        var studentQuery = mock(StudentQuery.class);
        var studentId = StudentId.generate();
        when(studentQuery.getCefrLevel(studentId)).thenReturn(Optional.of(CefrLevel.B1));
        var transition = new LevelChangeCbStudentDetailsTransition(studentQuery);
        var chat = chat(studentId.value().toString());
        chat.put(SELECTED_STUDENT_NAME, "Анна");
        var contextBefore = chat.contextView();

        var result = transition.transit(chat, Action.callback("levelchange", MESSAGE_ID));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_STUDENT_LEVEL_CHANGE);
        assertThat(chat.contextView()).isEqualTo(contextBefore);
        assertThat(result).isInstanceOfSatisfying(ActionResult.EditMessageText.class, edit -> {
            assertThat(edit.messageId()).isEqualTo(MESSAGE_ID);
            assertThat(edit.text()).isEqualTo(Messages.CHOOSE_NEW_LEVEL);
            assertThat(labels(edit.keyboard())).containsExactly("A1", "A2", "\u2713 B1", "B2", "C1", "C2",
                    Buttons.BACK);
        });
        verify(studentQuery, times(1)).getCefrLevel(studentId);
        verifyNoMoreInteractions(studentQuery);
    }

    @Test
    void shouldRenderKeyboardWithoutMarkerWhenLevelIsUnknown() {
        var studentQuery = mock(StudentQuery.class);
        var studentId = StudentId.generate();
        when(studentQuery.getCefrLevel(studentId)).thenReturn(Optional.empty());
        var transition = new LevelChangeCbStudentDetailsTransition(studentQuery);
        var chat = chat(studentId.value().toString());
        var contextBefore = chat.contextView();

        var result = transition.transit(chat, Action.callback("levelchange", MESSAGE_ID));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_STUDENT_LEVEL_CHANGE);
        assertThat(chat.contextView()).isEqualTo(contextBefore);
        assertThat(result).isInstanceOfSatisfying(ActionResult.EditMessageText.class, edit -> {
            assertThat(edit.text()).isEqualTo(Messages.CHOOSE_NEW_LEVEL);
            assertThat(labels(edit.keyboard())).containsExactly("A1", "A2", "B1", "B2", "C1", "C2", Buttons.BACK);
        });
        verify(studentQuery, times(1)).getCefrLevel(studentId);
        verifyNoMoreInteractions(studentQuery);
    }

    @Test
    void shouldRenderKeyboardWithoutMarkerWhenSelectedStudentIsMissing() {
        var studentQuery = mock(StudentQuery.class);
        var transition = new LevelChangeCbStudentDetailsTransition(studentQuery);
        var chat = chatWithoutSelectedStudent();

        var result = transition.transit(chat, Action.callback("levelchange", MESSAGE_ID));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_STUDENT_LEVEL_CHANGE);
        assertThat(chat.contextView()).isEmpty();
        assertThat(result).isInstanceOfSatisfying(ActionResult.EditMessageText.class, edit -> {
            assertThat(edit.text()).isEqualTo(Messages.CHOOSE_NEW_LEVEL);
            assertThat(labels(edit.keyboard())).containsExactly("A1", "A2", "B1", "B2", "C1", "C2", Buttons.BACK);
        });
        verifyNoInteractions(studentQuery);
    }

    @Test
    void shouldRenderKeyboardWithoutMarkerForBlankSelectedStudentId() {
        var studentQuery = mock(StudentQuery.class);
        var transition = new LevelChangeCbStudentDetailsTransition(studentQuery);
        var chat = chat("   ");

        var result = transition.transit(chat, Action.callback("levelchange", MESSAGE_ID));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_STUDENT_LEVEL_CHANGE);
        assertThat(labels(keyboard(result))).containsExactly("A1", "A2", "B1", "B2", "C1", "C2", Buttons.BACK);
        assertThat(chat.contextView()).containsEntry(SELECTED_STUDENT_ID.getValue(), "   ");
        verifyNoInteractions(studentQuery);
    }

    @Test
    void shouldRenderKeyboardWithoutMarkerForInvalidSelectedStudentId() {
        var studentQuery = mock(StudentQuery.class);
        var transition = new LevelChangeCbStudentDetailsTransition(studentQuery);
        var chat = chat("not-a-uuid");

        var result = transition.transit(chat, Action.callback("levelchange", MESSAGE_ID));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_STUDENT_LEVEL_CHANGE);
        assertThat(labels(keyboard(result))).containsExactly("A1", "A2", "B1", "B2", "C1", "C2", Buttons.BACK);
        assertThat(chat.contextView()).containsEntry(SELECTED_STUDENT_ID.getValue(), "not-a-uuid");
        verifyNoInteractions(studentQuery);
    }

    @Test
    void shouldRenderKeyboardWithoutMarkerForNonStringSelectedStudentId() {
        var studentQuery = mock(StudentQuery.class);
        var transition = new LevelChangeCbStudentDetailsTransition(studentQuery);
        var chat = chatWithoutSelectedStudent();
        chat.restoreContext(Map.of(SELECTED_STUDENT_ID.getValue(), 42));

        var result = transition.transit(chat, Action.callback("levelchange", MESSAGE_ID));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_STUDENT_LEVEL_CHANGE);
        assertThat(labels(keyboard(result))).containsExactly("A1", "A2", "B1", "B2", "C1", "C2", Buttons.BACK);
        assertThat(chat.contextView()).containsEntry(SELECTED_STUDENT_ID.getValue(), 42);
        verifyNoInteractions(studentQuery);
    }

    private static Chat chat(String selectedStudentId) {
        var chat = chatWithoutSelectedStudent();
        chat.put(SELECTED_STUDENT_ID, selectedStudentId);
        return chat;
    }

    private static Chat chatWithoutSelectedStudent() {
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.STUDENT_DETAILS);
        return chat;
    }

    private static List<List<ActionResult.InlineButton>> keyboard(ActionResult result) {
        return ((ActionResult.EditMessageText) result).keyboard();
    }

    private static List<String> labels(List<List<ActionResult.InlineButton>> keyboard) {
        return keyboard.stream().flatMap(List::stream).map(ActionResult.InlineButton::text).toList();
    }
}
