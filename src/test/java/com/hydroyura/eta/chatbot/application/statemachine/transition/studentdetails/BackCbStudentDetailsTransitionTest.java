package com.hydroyura.eta.chatbot.application.statemachine.transition.studentdetails;

import com.hydroyura.eta.chatbot.application.statemachine.transition.ChatTeacherResolver;
import com.hydroyura.eta.chatbot.application.statemachine.transition.StudentOptionsTestFixture;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.student.api.lesson.LessonId;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.api.student.StudentInfo;
import com.hydroyura.eta.student.api.student.StudentQuery;
import com.hydroyura.eta.teacher.api.teacher.FindTeacher;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_NAME;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BackCbStudentDetailsTransitionTest {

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
        var transition = new BackCbStudentDetailsTransition(new ChatTeacherResolver(findTeacher), studentQuery,
                optionsSupport);
        var chat = chat(ChatState.STUDENT_DETAILS, studentId);

        var result = transition.transit(chat, Action.callback("details:back", 42));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(chat.get(SELECTED_STUDENT_NAME, String.class)).isEqualTo("Anna");
        assertThat(StudentOptionsTestFixture.lessonButtonLabel(result)).isEqualTo(Buttons.CONTINUE_LESSON);
        assertThat(StudentOptionsTestFixture.lessonButtonCallbackData(result)).isEqualTo("action:startlesson");
        assertThat(chat.contextView()).containsOnlyKeys(SELECTED_STUDENT_ID.getValue(),
                SELECTED_STUDENT_NAME.getValue());
    }

    @Test
    void shouldRenderStartLessonLabelWhenSelectedStudentHasNoActiveLesson() {
        var findTeacher = mock(FindTeacher.class);
        var studentQuery = mock(StudentQuery.class);
        var studentId = StudentId.generate();
        when(findTeacher.getStudentIds(1L)).thenReturn(Set.of(studentId));
        when(studentQuery.findStudentsByIds(Set.of(studentId))).thenReturn(List.of(new StudentInfo(studentId, "Anna")));
        var transition = new BackCbStudentDetailsTransition(new ChatTeacherResolver(findTeacher), studentQuery,
                StudentOptionsTestFixture.chat(1L).student(studentId, "Anna").build());
        var chat = chat(ChatState.STUDENT_DETAILS, studentId);

        var result = transition.transit(chat, Action.callback("details:back", 42));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(StudentOptionsTestFixture.lessonButtonLabel(result)).isEqualTo(Buttons.START_LESSON);
    }

    @Test
    void shouldRenderStartLessonLabelWithoutSelectedStudentInContext() {
        var findTeacher = mock(FindTeacher.class);
        var studentQuery = mock(StudentQuery.class);
        when(findTeacher.getStudentIds(1L)).thenReturn(Set.of());
        when(studentQuery.findStudentsByIds(Set.of())).thenReturn(List.of());
        var transition = new BackCbStudentDetailsTransition(new ChatTeacherResolver(findTeacher), studentQuery,
                StudentOptionsTestFixture.chat(1L).build());
        var chat = chat(ChatState.STUDENT_DETAILS, null);

        var result = transition.transit(chat, Action.callback("details:back", 42));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(result).isInstanceOfSatisfying(ActionResult.EditMessageText.class,
                edit -> assertThat(edit.text()).isEqualTo("🧑‍🎓 Ученик: ?"));
        assertThat(StudentOptionsTestFixture.lessonButtonLabel(result)).isEqualTo(Buttons.START_LESSON);
    }

    @Test
    void shouldRenderStartLessonLabelWithInvalidSelectedStudentId() {
        var findTeacher = mock(FindTeacher.class);
        var studentQuery = mock(StudentQuery.class);
        when(findTeacher.getStudentIds(1L)).thenReturn(Set.of());
        var transition = new BackCbStudentDetailsTransition(new ChatTeacherResolver(findTeacher), studentQuery,
                StudentOptionsTestFixture.chat(1L).build());
        var chat = chat(ChatState.STUDENT_DETAILS, null);
        chat.put(SELECTED_STUDENT_ID, "not-a-uuid");
        when(studentQuery.findStudentsByIds(Set.of())).thenReturn(List.of());

        var result = transition.transit(chat, Action.callback("details:back", 42));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(StudentOptionsTestFixture.lessonButtonLabel(result)).isEqualTo(Buttons.START_LESSON);
    }

    private Chat chat(ChatState state, StudentId studentId) {
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(state);
        if (studentId != null) {
            chat.put(SELECTED_STUDENT_ID, studentId.value().toString());
            chat.put(SELECTED_STUDENT_NAME, "Anna");
        }
        return chat;
    }
}
