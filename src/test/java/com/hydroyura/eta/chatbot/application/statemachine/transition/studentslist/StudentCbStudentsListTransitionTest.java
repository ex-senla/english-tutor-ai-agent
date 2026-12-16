package com.hydroyura.eta.chatbot.application.statemachine.transition.studentslist;

import com.hydroyura.eta.chatbot.application.statemachine.transition.ChatTeacherResolver;
import com.hydroyura.eta.chatbot.application.statemachine.transition.StudentOptionsSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.StudentOptionsTestFixture;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.student.api.lesson.LessonId;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.api.student.StudentInfo;
import com.hydroyura.eta.student.api.student.StudentQuery;
import com.hydroyura.eta.teacher.api.teacher.FindTeacher;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_NAME;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class StudentCbStudentsListTransitionTest {

    @Test
    void shouldSelectExistingStudent() {
        var findTeacher = mock(FindTeacher.class);
        var studentQuery = mock(StudentQuery.class);
        var studentId = StudentId.generate();
        when(findTeacher.getStudentIds(1L)).thenReturn(Set.of(studentId));
        when(studentQuery.findStudentsByIds(Set.of(studentId))).thenReturn(List.of(new StudentInfo(studentId, "Anna")));

        var transition = new StudentCbStudentsListTransition(resolver(findTeacher), studentQuery,
                optionsSupport(studentId));

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.STUDENTS_LIST);

        var result = transition.transit(chat, Action.callback(Callbacks.STUDENT + ":" + studentId.value().toString(),
                42));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(chat.get(SELECTED_STUDENT_ID, String.class)).isEqualTo(studentId.value().toString());
        assertThat(chat.get(SELECTED_STUDENT_NAME, String.class)).isEqualTo("Anna");
        assertThat(result).isInstanceOf(ActionResult.EditMessageText.class);
        assertThat(StudentOptionsTestFixture.lessonButtonLabel(result)).isEqualTo(Buttons.START_LESSON);
    }

    @Test
    void shouldRenderContinueLessonLabelWhenSelectedStudentHasActiveLesson() {
        var findTeacher = mock(FindTeacher.class);
        var studentQuery = mock(StudentQuery.class);
        var studentId = StudentId.generate();
        when(findTeacher.getStudentIds(1L)).thenReturn(Set.of(studentId));
        when(studentQuery.findStudentsByIds(Set.of(studentId))).thenReturn(List.of(new StudentInfo(studentId, "Anna")));
        var optionsSupport = StudentOptionsTestFixture.chat(1L)
                .student(studentId, "Anna")
                .activeLesson(studentId, LessonId.generate())
                .build();

        var transition = new StudentCbStudentsListTransition(resolver(findTeacher), studentQuery, optionsSupport);

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.STUDENTS_LIST);

        var result = transition.transit(chat, Action.callback(Callbacks.STUDENT + ":" + studentId.value().toString(),
                42));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(StudentOptionsTestFixture.lessonButtonLabel(result)).isEqualTo(Buttons.CONTINUE_LESSON);
        assertThat(StudentOptionsTestFixture.lessonButtonCallbackData(result))
                .isEqualTo(Callbacks.ACTION + ":" + Callbacks.START_LESSON);
        assertThat(chat.contextView()).containsOnlyKeys(SELECTED_STUDENT_ID.getValue(),
                SELECTED_STUDENT_NAME.getValue());
    }

    @Test
    void shouldRenderStartLessonLabelWhenOnlyAnotherStudentHasActiveLesson() {
        var findTeacher = mock(FindTeacher.class);
        var studentQuery = mock(StudentQuery.class);
        var anna = StudentId.generate();
        var boris = StudentId.generate();
        when(findTeacher.getStudentIds(1L)).thenReturn(Set.of(anna, boris));
        when(studentQuery.findStudentsByIds(Set.of(anna, boris)))
                .thenReturn(List.of(new StudentInfo(anna, "Anna"), new StudentInfo(boris, "Борис")));
        var optionsSupport = StudentOptionsTestFixture.chat(1L)
                .student(anna, "Anna")
                .student(boris, "Борис")
                .activeLesson(boris, LessonId.generate())
                .build();

        var transition = new StudentCbStudentsListTransition(resolver(findTeacher), studentQuery, optionsSupport);

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.STUDENTS_LIST);

        var result = transition.transit(chat, Action.callback(Callbacks.STUDENT + ":" + anna.value().toString(), 42));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(chat.get(SELECTED_STUDENT_ID, String.class)).isEqualTo(anna.value().toString());
        assertThat(StudentOptionsTestFixture.lessonButtonLabel(result)).isEqualTo(Buttons.START_LESSON);
    }

    @Test
    void shouldHandleDeletedStudentWithoutPollutingContext() {
        var findTeacher = mock(FindTeacher.class);
        var studentQuery = mock(StudentQuery.class);
        var deletedId = StudentId.generate();
        var aliveId = StudentId.generate();
        when(findTeacher.getStudentIds(1L)).thenReturn(Set.of(deletedId, aliveId));
        when(studentQuery.findStudentsByIds(Set.of(deletedId, aliveId)))
                .thenReturn(List.of(new StudentInfo(aliveId, "Bob")));

        var transition = new StudentCbStudentsListTransition(resolver(findTeacher), studentQuery,
                optionsSupport(aliveId));

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.STUDENTS_LIST);

        var result = transition.transit(chat, Action.callback(Callbacks.STUDENT + ":" + deletedId.value().toString(),
                42));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENTS_LIST);
        assertThat(chat.contextView()).doesNotContainKeys(SELECTED_STUDENT_ID.getValue(), SELECTED_STUDENT_NAME
                .getValue());
        assertThat(result).isInstanceOf(ActionResult.EditMessageText.class);
        assertThat(((ActionResult.EditMessageText) result).text()).isEqualTo(Messages.STUDENT_NOT_FOUND_OR_DELETED);
    }

    @Test
    void shouldHandleNonExistingStudent() {
        var findTeacher = mock(FindTeacher.class);
        var studentQuery = mock(StudentQuery.class);
        var aliveId = StudentId.generate();
        var unknownId = StudentId.generate();
        when(findTeacher.getStudentIds(1L)).thenReturn(Set.of(aliveId));
        when(studentQuery.findStudentsByIds(Set.of(aliveId))).thenReturn(List.of(new StudentInfo(aliveId, "Bob")));

        var transition = new StudentCbStudentsListTransition(resolver(findTeacher), studentQuery,
                optionsSupport(aliveId));

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.STUDENTS_LIST);

        var result = transition.transit(chat, Action.callback(Callbacks.STUDENT + ":" + unknownId.value().toString(),
                42));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENTS_LIST);
        assertThat(chat.contextView()).doesNotContainKeys(SELECTED_STUDENT_ID.getValue(), SELECTED_STUDENT_NAME
                .getValue());
        assertThat(((ActionResult.EditMessageText) result).text()).isEqualTo(Messages.STUDENT_NOT_FOUND_OR_DELETED);
    }

    private StudentOptionsSupport optionsSupport(StudentId studentId) {
        return StudentOptionsTestFixture.chat(1L).student(studentId, "Anna").build();
    }

    private ChatTeacherResolver resolver(FindTeacher findTeacher) {
        return new ChatTeacherResolver(findTeacher);
    }
}
