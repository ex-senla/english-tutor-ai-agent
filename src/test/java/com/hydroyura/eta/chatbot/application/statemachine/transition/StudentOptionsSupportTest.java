package com.hydroyura.eta.chatbot.application.statemachine.transition;

import com.hydroyura.eta.chatbot.application.statemachine.transition.lesson.ActiveLessonSupport;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.students.StudentView;
import com.hydroyura.eta.student.api.lesson.LessonId;
import com.hydroyura.eta.student.api.student.StudentId;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StudentOptionsSupportTest {

    @Test
    void optionsShouldPassMessageIdNameAndActiveLessonFlag() {
        var activeLessonSupport = mock(ActiveLessonSupport.class);
        var chat = chat();
        when(activeLessonSupport.hasActiveLesson(chat)).thenReturn(true);
        var support = new StudentOptionsSupport(activeLessonSupport);

        var result = support.options(chat, 5, "Анна");

        assertThat(result).isInstanceOfSatisfying(ActionResult.EditMessageText.class, edit -> {
            assertThat(edit.messageId()).isEqualTo(5);
            assertThat(edit.text()).isEqualTo("Ученик: Анна");
            assertThat(edit.keyboard()).isEqualTo(StudentView.optionsKeyboard(true));
        });
        verify(activeLessonSupport).hasActiveLesson(chat);
    }

    @Test
    void optionsShouldUseStartLessonLabelWithoutActiveLesson() {
        var activeLessonSupport = mock(ActiveLessonSupport.class);
        var chat = chat();
        when(activeLessonSupport.hasActiveLesson(chat)).thenReturn(false);
        var support = new StudentOptionsSupport(activeLessonSupport);

        var result = support.options(chat, 5, "Анна");

        assertThat(StudentOptionsTestFixture.lessonButtonLabel(result)).isEqualTo(Buttons.START_LESSON);
        verify(activeLessonSupport).hasActiveLesson(chat);
    }

    @Test
    void optionsFreshShouldUseDynamicLabel() {
        var activeLessonSupport = mock(ActiveLessonSupport.class);
        var chat = chat();
        when(activeLessonSupport.hasActiveLesson(chat)).thenReturn(true);
        var support = new StudentOptionsSupport(activeLessonSupport);

        var result = support.optionsFresh(chat, "Анна");

        assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithInlineKeyboard.class, inline -> {
            assertThat(inline.text()).isEqualTo("Ученик: Анна");
            assertThat(inline.cleanupMessageId()).isNull();
        });
        assertThat(StudentOptionsTestFixture.lessonButtonLabel(result)).isEqualTo(Buttons.CONTINUE_LESSON);
        verify(activeLessonSupport).hasActiveLesson(chat);
    }

    @Test
    void keyboardShouldUseDynamicLabel() {
        var activeLessonSupport = mock(ActiveLessonSupport.class);
        var chat = chat();
        when(activeLessonSupport.hasActiveLesson(chat)).thenReturn(true);
        var support = new StudentOptionsSupport(activeLessonSupport);

        var keyboard = support.keyboard(chat);

        assertThat(keyboard).hasSize(5);
        assertThat(keyboard.get(0)).containsExactly(
                new ActionResult.InlineButton(Buttons.CONTINUE_LESSON, "action:startlesson"));
        verify(activeLessonSupport).hasActiveLesson(chat);
    }

    @Test
    void renderShouldNotMutateChatStateOrContext() {
        var studentId = StudentId.generate();
        var support = StudentOptionsTestFixture.chat(1L)
                .student(studentId, "Анна")
                .activeLesson(studentId, LessonId.generate())
                .build();
        var chat = chat();
        chat.put(SELECTED_STUDENT_ID, studentId.value().toString());
        var contextBefore = chat.contextView();

        var result = support.optionsFresh(chat, "Анна");

        assertThat(StudentOptionsTestFixture.lessonButtonLabel(result)).isEqualTo(Buttons.CONTINUE_LESSON);
        assertThat(chat.contextView()).isEqualTo(contextBefore);
        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
    }

    @Test
    void renderShouldFallBackToStartLessonWithoutSelectedStudentId() {
        var support = StudentOptionsTestFixture.chat(1L).build();
        var chat = chat();

        var result = support.optionsFresh(chat, "Анна");

        assertThat(StudentOptionsTestFixture.lessonButtonLabel(result)).isEqualTo(Buttons.START_LESSON);
        assertThat(chat.contextView()).isEmpty();
    }

    @Test
    void renderShouldFallBackToStartLessonForInvalidSelectedStudentId() {
        var support = StudentOptionsTestFixture.chat(1L).build();
        var chat = chat();
        chat.put(SELECTED_STUDENT_ID, "not-a-uuid");

        var result = support.keyboard(chat);

        assertThat(result.get(0)).containsExactly(
                new ActionResult.InlineButton(Buttons.START_LESSON, "action:startlesson"));
        assertThat(chat.contextView()).containsEntry(SELECTED_STUDENT_ID.getValue(), "not-a-uuid");
    }

    @Test
    void renderShouldFallBackToStartLessonForUnexpectedSelectedStudentIdType() {
        var support = StudentOptionsTestFixture.chat(1L).build();
        var chat = chat();
        chat.restoreContext(Map.of(SELECTED_STUDENT_ID.getValue(), 42));

        var result = support.optionsFresh(chat, "Анна");

        assertThat(StudentOptionsTestFixture.lessonButtonLabel(result)).isEqualTo(Buttons.START_LESSON);
        assertThat(chat.contextView()).containsEntry(SELECTED_STUDENT_ID.getValue(), 42);
    }

    private Chat chat() {
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.STUDENT_OPTIONS);
        return chat;
    }
}
