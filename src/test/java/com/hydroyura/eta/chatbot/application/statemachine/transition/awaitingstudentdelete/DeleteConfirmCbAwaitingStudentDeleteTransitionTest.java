package com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingstudentdelete;

import com.hydroyura.eta.chatbot.application.statemachine.transition.ChatTeacherResolver;
import com.hydroyura.eta.chatbot.application.statemachine.transition.studentdetails.DeleteCbStudentDetailsTransition;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryStats;
import com.hydroyura.eta.student.api.lesson.FindActiveLesson;
import com.hydroyura.eta.student.api.student.CefrLevel;
import com.hydroyura.eta.student.api.student.DeleteStudent;
import com.hydroyura.eta.student.api.student.DeleteStudentCommand;
import com.hydroyura.eta.student.api.student.StudentDetails;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.api.student.StudentInfo;
import com.hydroyura.eta.student.api.student.StudentQuery;
import com.hydroyura.eta.teacher.api.teacher.FindTeacher;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.ACTIVE_INLINE_MENU_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_NAME;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.STUDENT_DELETE_CONFIRMATION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class DeleteConfirmCbAwaitingStudentDeleteTransitionTest {

    @Test
    void shouldDeleteAndClearContextAndShowList() {
        var deleteStudent = mock(DeleteStudent.class);
        var findTeacher = mock(FindTeacher.class);
        var studentQuery = mock(StudentQuery.class);

        var deletedId = StudentId.generate();
        var remaining = new StudentInfo(StudentId.generate(), "Bob");
        when(findTeacher.getStudentIds(1L)).thenReturn(Set.of(deletedId, remaining.id()));
        when(studentQuery.findStudentsByIds(Set.of(deletedId, remaining.id()))).thenReturn(List.of(remaining));

        var transition = new DeleteConfirmCbAwaitingStudentDeleteTransition(deleteStudent, resolver(findTeacher),
                studentQuery);

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.put(ACTIVE_INLINE_MENU_ID, 42);
        chat.put(SELECTED_STUDENT_ID, deletedId.value().toString());
        chat.put(SELECTED_STUDENT_NAME, "Anna");

        var result = transition.transit(chat, Action.callback(confirmData(chat.beginStudentDelete(42)), 42));

        var captor = ArgumentCaptor.forClass(DeleteStudentCommand.class);
        verify(deleteStudent).execute(captor.capture());
        assertThat(captor.getValue().studentId()).isEqualTo(deletedId);

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENTS_LIST);
        assertThat(chat.contextView()).doesNotContainKeys(SELECTED_STUDENT_ID.getValue(),
                SELECTED_STUDENT_NAME.getValue(), STUDENT_DELETE_CONFIRMATION.getValue());

        assertThat(result).isInstanceOf(ActionResult.EditMessageText.class);
        var edit = (ActionResult.EditMessageText) result;
        assertThat(edit.text()).isEqualTo(Messages.STUDENT_DELETED);
        var buttons = edit.keyboard().stream().flatMap(List::stream)
                .map(ActionResult.InlineButton::text)
                .toList();
        assertThat(buttons).contains("Bob").doesNotContain("Anna");
    }

    @Test
    void shouldShowEmptyListWhenLastStudentDeleted() {
        var deleteStudent = mock(DeleteStudent.class);
        var findTeacher = mock(FindTeacher.class);
        var studentQuery = mock(StudentQuery.class);

        var deletedId = StudentId.generate();
        when(findTeacher.getStudentIds(1L)).thenReturn(Set.of(deletedId));
        when(studentQuery.findStudentsByIds(Set.of(deletedId))).thenReturn(List.of());

        var transition = new DeleteConfirmCbAwaitingStudentDeleteTransition(deleteStudent, resolver(findTeacher),
                studentQuery);

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.put(ACTIVE_INLINE_MENU_ID, 42);
        chat.put(SELECTED_STUDENT_ID, deletedId.value().toString());
        chat.put(SELECTED_STUDENT_NAME, "Anna");

        var result = transition.transit(chat, Action.callback(confirmData(chat.beginStudentDelete(42)), 42));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENTS_LIST);
        var edit = (ActionResult.EditMessageText) result;
        assertThat(edit.text()).isEqualTo(Messages.NO_STUDENTS);
        assertThat(edit.keyboard()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"legacy",
            "emptyToken",
            "extraPart",
            "wrongMessage",
            "noActiveMenu",
            "otherStudent",
            "noBinding",
            "wrongBindingType",
            "invalidToken",
            "invalidStudent"})
    void shouldRejectWithoutChangingChatOrCallingPorts(String condition) {
        var deleteStudent = mock(DeleteStudent.class);
        var resolver = mock(ChatTeacherResolver.class);
        var studentQuery = mock(StudentQuery.class);
        var transition = new DeleteConfirmCbAwaitingStudentDeleteTransition(deleteStudent, resolver, studentQuery);
        var studentId = StudentId.generate().value().toString();
        var chat = selectedChat(studentId);
        var token = chat.beginStudentDelete(42);
        var data = confirmData(token);
        var messageId = 42;
        switch (condition) {
            case "legacy" -> data = Callbacks.STUDENT_DELETE_CONFIRM;
            case "emptyToken" -> data = confirmData("");
            case "extraPart" -> data += ":extra";
            case "wrongMessage" -> messageId = 43;
            case "noActiveMenu" -> chat.remove(ACTIVE_INLINE_MENU_ID);
            case "otherStudent" -> chat.put(SELECTED_STUDENT_ID, StudentId.generate().value().toString());
            case "noBinding" -> chat.remove(STUDENT_DELETE_CONFIRMATION);
            case "wrongBindingType" -> chat.restoreContext(Map.of(STUDENT_DELETE_CONFIRMATION.getValue(), token));
            case "invalidToken" -> {
                data = confirmData("not-a-uuid");
                chat.putStringList(STUDENT_DELETE_CONFIRMATION, List.of(studentId, "42", "not-a-uuid"));
            }
            case "invalidStudent" -> {
                chat.put(SELECTED_STUDENT_ID, "not-a-uuid");
                chat.putStringList(STUDENT_DELETE_CONFIRMATION, List.of("not-a-uuid", "42", token));
            }
            default -> throw new AssertionError(condition);
        }
        assertRejected(transition, chat, Action.callback(data, messageId));
        verifyNoInteractions(deleteStudent, resolver, studentQuery);
    }

    @Test
    void shouldRejectLegacyAndEarlierOpeningOfSameMessage() {
        var deleteStudent = mock(DeleteStudent.class);
        var resolver = mock(ChatTeacherResolver.class);
        var studentQuery = mock(StudentQuery.class);
        var studentId = StudentId.generate();
        when(studentQuery.findStudentDetails(studentId)).thenReturn(Optional.of(
                new StudentDetails("Boris", new DictionaryStats(0, 0, 0, 0), false, CefrLevel.B1)));
        var confirm = new DeleteConfirmCbAwaitingStudentDeleteTransition(deleteStudent, resolver, studentQuery);
        var cancel = new BackCbAwaitingStudentDeleteTransition(studentQuery);
        var open = new DeleteCbStudentDetailsTransition(mock(FindActiveLesson.class));
        var chat = selectedChat(studentId.value().toString());
        chat.updateState(ChatState.AWAITING_STUDENT_DELETE);
        assertRejected(confirm, chat, Action.callback(Callbacks.STUDENT_DELETE_CONFIRM, 42));
        verifyNoInteractions(deleteStudent, resolver, studentQuery);
        var first = cancelAndOpen(chat, cancel, open);
        var second = cancelAndOpen(chat, cancel, open);
        assertThat(second).isNotEqualTo(first);
        assertRejected(confirm, chat, Action.callback(first, 42));
        verifyNoInteractions(deleteStudent, resolver);
        verify(studentQuery, times(2)).findStudentDetails(studentId);
        verifyNoMoreInteractions(studentQuery);
        confirm.transit(chat, Action.callback(second, 42));
        verify(deleteStudent).execute(new DeleteStudentCommand(studentId));
        verifyNoMoreInteractions(deleteStudent);
        assertThat(chat.getState()).isEqualTo(ChatState.STUDENTS_LIST);
        assertThat(chat.contextView()).doesNotContainKeys(SELECTED_STUDENT_ID.getValue(),
                SELECTED_STUDENT_NAME.getValue(), STUDENT_DELETE_CONFIRMATION.getValue());
    }

    private static String cancelAndOpen(Chat chat, BackCbAwaitingStudentDeleteTransition cancel,
            DeleteCbStudentDetailsTransition open) {
        var card = (ActionResult.EditMessageText) cancel.transit(chat, Action.callback("back:main", 42));
        assertThat(card.text()).contains("Boris");
        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_DETAILS);
        assertThat(chat.getStringList(STUDENT_DELETE_CONFIRMATION)).isNull();
        var edit = (ActionResult.EditMessageText) open.transit(chat, Action.callback(Callbacks.STUDENT_DELETE, 42));
        assertThat(edit.messageId()).isEqualTo(42);
        var data = edit.keyboard().stream().flatMap(List::stream).filter(button -> Buttons.DELETE_CONFIRM.equals(
                button.text())).findFirst().orElseThrow().callbackData();
        assertThat(data).matches("studentdelok:[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}");
        assertThat(data.getBytes(StandardCharsets.UTF_8)).hasSize(49);
        return data;
    }

    private static Chat selectedChat(String studentId) {
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.put(SELECTED_STUDENT_ID, studentId);
        chat.put(SELECTED_STUDENT_NAME, "Boris");
        chat.put(ACTIVE_INLINE_MENU_ID, 42);
        return chat;
    }

    private static void assertRejected(DeleteConfirmCbAwaitingStudentDeleteTransition transition, Chat chat,
            Action.Callback callback) {
        var before = chat.contextView();
        assertThat(transition.transit(chat, callback)).isEqualTo(new ActionResult.TextResponse(
                Messages.BUTTON_NOT_ACTIVE));
        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_STUDENT_DELETE);
        assertThat(chat.contextView()).isEqualTo(before);
    }

    private static String confirmData(String token) {
        return Callbacks.STUDENT_DELETE_CONFIRM + ":" + token;
    }

    private ChatTeacherResolver resolver(FindTeacher findTeacher) {
        return new ChatTeacherResolver(findTeacher);
    }
}
