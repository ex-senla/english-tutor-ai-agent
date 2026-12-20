package com.hydroyura.eta.chatbot.application.statemachine.transition;

import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.student.api.student.CefrLevel;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.api.student.StudentQuery;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class StudentSupportTest {

    @Test
    void currentLevelShouldReadLevelOfSelectedStudent() {
        var studentQuery = mock(StudentQuery.class);
        var studentId = StudentId.generate();
        when(studentQuery.getCefrLevel(studentId)).thenReturn(Optional.of(CefrLevel.B1));
        var chat = chat();
        chat.put(SELECTED_STUDENT_ID, studentId.value().toString());
        var contextBefore = chat.contextView();

        var level = StudentSupport.currentLevel(studentQuery, chat);

        assertThat(level).contains(CefrLevel.B1);
        assertThat(chat.contextView()).isEqualTo(contextBefore);
        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_STUDENT_LEVEL_CHANGE);
        verify(studentQuery, times(1)).getCefrLevel(studentId);
        verifyNoMoreInteractions(studentQuery);
    }

    @Test
    void currentLevelShouldBeEmptyWhenSelectedStudentIsNotFound() {
        var studentQuery = mock(StudentQuery.class);
        var studentId = StudentId.generate();
        when(studentQuery.getCefrLevel(studentId)).thenReturn(Optional.empty());
        var chat = chat();
        chat.put(SELECTED_STUDENT_ID, studentId.value().toString());

        var level = StudentSupport.currentLevel(studentQuery, chat);

        assertThat(level).isEmpty();
        verify(studentQuery, times(1)).getCefrLevel(studentId);
        verifyNoMoreInteractions(studentQuery);
    }

    @Test
    void currentLevelShouldBeEmptyWhenSelectedStudentIsMissing() {
        var studentQuery = mock(StudentQuery.class);
        var chat = chat();

        var level = StudentSupport.currentLevel(studentQuery, chat);

        assertThat(level).isEmpty();
        assertThat(chat.contextView()).isEmpty();
        verifyNoInteractions(studentQuery);
    }

    @ParameterizedTest
    @ValueSource(strings = {"",
            "   "})
    void currentLevelShouldBeEmptyWhenSelectedStudentIsBlank(String value) {
        var studentQuery = mock(StudentQuery.class);
        var chat = chat();
        chat.put(SELECTED_STUDENT_ID, value);

        var level = StudentSupport.currentLevel(studentQuery, chat);

        assertThat(level).isEmpty();
        assertThat(chat.contextView()).containsEntry(SELECTED_STUDENT_ID.getValue(), value);
        verifyNoInteractions(studentQuery);
    }

    @ParameterizedTest
    @ValueSource(strings = {"not-a-uuid",
            "123"})
    void currentLevelShouldBeEmptyWhenSelectedStudentIsNotUuid(String value) {
        var studentQuery = mock(StudentQuery.class);
        var chat = chat();
        chat.put(SELECTED_STUDENT_ID, value);

        var level = StudentSupport.currentLevel(studentQuery, chat);

        assertThat(level).isEmpty();
        assertThat(chat.contextView()).containsEntry(SELECTED_STUDENT_ID.getValue(), value);
        verifyNoInteractions(studentQuery);
    }

    @Test
    void currentLevelShouldBeEmptyForTruncatedUuid() {
        var studentQuery = mock(StudentQuery.class);
        var truncated = StudentId.generate().value().toString().substring(0, 20);
        var chat = chat();
        chat.put(SELECTED_STUDENT_ID, truncated);

        var level = StudentSupport.currentLevel(studentQuery, chat);

        assertThat(level).isEmpty();
        assertThat(chat.contextView()).containsEntry(SELECTED_STUDENT_ID.getValue(), truncated);
        verifyNoInteractions(studentQuery);
    }

    @Test
    void currentLevelShouldBeEmptyForNonStringSelectedStudentId() {
        var studentQuery = mock(StudentQuery.class);
        var chat = chat();
        chat.restoreContext(Map.of(SELECTED_STUDENT_ID.getValue(), 42));

        var level = StudentSupport.currentLevel(studentQuery, chat);

        assertThat(level).isEmpty();
        assertThat(chat.contextView()).containsEntry(SELECTED_STUDENT_ID.getValue(), 42);
        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_STUDENT_LEVEL_CHANGE);
        verifyNoInteractions(studentQuery);
    }

    private static Chat chat() {
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.AWAITING_STUDENT_LEVEL_CHANGE);
        return chat;
    }
}
