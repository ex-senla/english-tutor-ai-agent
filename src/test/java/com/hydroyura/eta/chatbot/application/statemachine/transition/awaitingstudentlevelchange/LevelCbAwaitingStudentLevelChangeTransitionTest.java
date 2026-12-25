package com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingstudentlevelchange;

import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryStats;
import com.hydroyura.eta.student.api.student.CefrLevel;
import com.hydroyura.eta.student.api.student.ChangeStudentLevel;
import com.hydroyura.eta.student.api.student.ChangeStudentLevelCommand;
import com.hydroyura.eta.student.api.student.StudentDetails;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.api.student.StudentQuery;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class LevelCbAwaitingStudentLevelChangeTransitionTest {

    private static final int MESSAGE_ID = 42;

    @Test
    void shouldChangeLevelAndReturnToDetails() {
        var studentQuery = mock(StudentQuery.class);
        var changeStudentLevel = mock(ChangeStudentLevel.class);

        var studentId = StudentId.generate();
        when(studentQuery.findStudentDetails(studentId)).thenReturn(Optional.of(
                new StudentDetails("Иван", new DictionaryStats(3, 1, 1, 1), false, CefrLevel.C1)));

        var transition = new LevelCbAwaitingStudentLevelChangeTransition(studentQuery, changeStudentLevel);

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.put(SELECTED_STUDENT_ID, studentId.value().toString());

        var result = transition.transit(chat, Action.callback("level" + ":" + "C1", MESSAGE_ID));

        var captor = ArgumentCaptor.forClass(ChangeStudentLevelCommand.class);
        verify(changeStudentLevel).execute(captor.capture());
        assertThat(captor.getValue().studentId()).isEqualTo(studentId);
        assertThat(captor.getValue().level()).isEqualTo(CefrLevel.C1);
        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_DETAILS);
        assertThat(result).isInstanceOfSatisfying(ActionResult.EditMessageText.class, edit -> {
            assertThat(edit.messageId()).isEqualTo(MESSAGE_ID);
            assertThat(edit.text()).contains("Уровень: C1");
            assertThat(labels(edit.keyboard())).containsExactly(Buttons.CHANGE_LEVEL, Buttons.PROGRESS,
                    Buttons.DELETE_STUDENT, Buttons.BACK);
        });
        verify(studentQuery).findStudentDetails(studentId);
        verify(studentQuery, never()).getCefrLevel(any());
        verifyNoMoreInteractions(studentQuery);
    }

    @Test
    void shouldReturnKeyboardWithMarkerOnInvalidPayload() {
        var studentQuery = mock(StudentQuery.class);
        var changeStudentLevel = mock(ChangeStudentLevel.class);

        var studentId = StudentId.generate();
        when(studentQuery.getCefrLevel(studentId)).thenReturn(Optional.of(CefrLevel.A2));

        var transition = new LevelCbAwaitingStudentLevelChangeTransition(studentQuery, changeStudentLevel);

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.AWAITING_STUDENT_LEVEL_CHANGE);
        chat.put(SELECTED_STUDENT_ID, studentId.value().toString());
        var contextBefore = chat.contextView();

        var result = transition.transit(chat, Action.callback("level" + ":" + "ZZ", MESSAGE_ID));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_STUDENT_LEVEL_CHANGE);
        assertThat(chat.contextView()).isEqualTo(contextBefore);
        assertThat(result).isInstanceOfSatisfying(ActionResult.EditMessageText.class, edit -> {
            assertThat(edit.messageId()).isEqualTo(MESSAGE_ID);
            assertThat(edit.text()).isEqualTo(Messages.USE_BUTTONS_BELOW);
            assertThat(labels(edit.keyboard())).containsExactly("A1", "\u2713 A2", "B1", "B2", "C1", "C2",
                    Buttons.BACK);
            assertThat(callbacks(edit.keyboard())).containsExactly("level:A1", "level:A2", "level:B1", "level:B2",
                    "level:C1", "level:C2", "back:main");
        });
        verify(studentQuery, times(1)).getCefrLevel(studentId);
        verifyNoMoreInteractions(studentQuery);
        verifyNoInteractions(changeStudentLevel);
    }

    @Test
    void shouldReturnKeyboardWithoutMarkerOnInvalidPayloadWhenLevelIsUnknown() {
        var studentQuery = mock(StudentQuery.class);
        var changeStudentLevel = mock(ChangeStudentLevel.class);

        var studentId = StudentId.generate();
        when(studentQuery.getCefrLevel(studentId)).thenReturn(Optional.empty());

        var transition = new LevelCbAwaitingStudentLevelChangeTransition(studentQuery, changeStudentLevel);

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.AWAITING_STUDENT_LEVEL_CHANGE);
        chat.put(SELECTED_STUDENT_ID, studentId.value().toString());

        var result = transition.transit(chat, Action.callback("level" + ":" + "ZZ", MESSAGE_ID));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_STUDENT_LEVEL_CHANGE);
        assertThat(result).isInstanceOfSatisfying(ActionResult.EditMessageText.class, edit -> assertThat(labels(edit
                .keyboard())).containsExactly("A1", "A2", "B1", "B2", "C1", "C2",
                        Buttons.BACK));
        verify(studentQuery, times(1)).getCefrLevel(studentId);
        verifyNoMoreInteractions(studentQuery);
        verifyNoInteractions(changeStudentLevel);
    }

    @Test
    void shouldReturnKeyboardWithoutMarkerOnInvalidPayloadWithoutSelectedStudent() {
        var studentQuery = mock(StudentQuery.class);
        var changeStudentLevel = mock(ChangeStudentLevel.class);

        var transition = new LevelCbAwaitingStudentLevelChangeTransition(studentQuery, changeStudentLevel);

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.AWAITING_STUDENT_LEVEL_CHANGE);

        var result = transition.transit(chat, Action.callback("level" + ":" + "ZZ", MESSAGE_ID));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_STUDENT_LEVEL_CHANGE);
        assertThat(result).isInstanceOfSatisfying(ActionResult.EditMessageText.class, edit -> {
            assertThat(edit.text()).isEqualTo(Messages.USE_BUTTONS_BELOW);
            assertThat(labels(edit.keyboard())).containsExactly("A1", "A2", "B1", "B2", "C1", "C2", Buttons.BACK);
        });
        verifyNoInteractions(studentQuery, changeStudentLevel);
    }

    @Test
    void shouldReturnKeyboardWithoutMarkerOnInvalidPayloadForCorruptedSelectedStudentId() {
        var studentQuery = mock(StudentQuery.class);
        var changeStudentLevel = mock(ChangeStudentLevel.class);

        var transition = new LevelCbAwaitingStudentLevelChangeTransition(studentQuery, changeStudentLevel);

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.AWAITING_STUDENT_LEVEL_CHANGE);
        chat.restoreContext(Map.of(SELECTED_STUDENT_ID.getValue(), 42));

        var result = transition.transit(chat, Action.callback("level" + ":" + "ZZ", MESSAGE_ID));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_STUDENT_LEVEL_CHANGE);
        assertThat(labels(((ActionResult.EditMessageText) result).keyboard()))
                .containsExactly("A1", "A2", "B1", "B2", "C1", "C2", Buttons.BACK);
        verifyNoInteractions(studentQuery, changeStudentLevel);
    }

    private static List<String> labels(List<List<ActionResult.InlineButton>> keyboard) {
        return keyboard.stream().flatMap(List::stream).map(ActionResult.InlineButton::text).toList();
    }

    private static List<String> callbacks(List<List<ActionResult.InlineButton>> keyboard) {
        return keyboard.stream().flatMap(List::stream).map(ActionResult.InlineButton::callbackData).toList();
    }
}
