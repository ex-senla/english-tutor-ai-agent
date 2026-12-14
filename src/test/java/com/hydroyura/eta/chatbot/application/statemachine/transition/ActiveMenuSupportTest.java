package com.hydroyura.eta.chatbot.application.statemachine.transition;

import com.hydroyura.eta.chatbot.application.statemachine.transition.lesson.ActiveLesson;
import com.hydroyura.eta.chatbot.application.statemachine.transition.lesson.ActiveLessonSupport;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.student.api.lesson.LessonId;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.teacher.api.teacher.FindTeacher;
import com.hydroyura.eta.teacher.api.teacher.TeacherDirectory;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import com.hydroyura.eta.teacher.api.teacher.TeacherInfo;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.ACTING_TEACHER_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.ADMIN_SELECTED_TEACHER_NAME;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ActiveMenuSupportTest {

    private final FindTeacher findTeacher = mock(FindTeacher.class);

    private final TeacherDirectory teacherDirectory = mock(TeacherDirectory.class);

    private final ActiveLessonSupport activeLessonSupport = mock(ActiveLessonSupport.class);

    private final ActiveMenuSupport support = new ActiveMenuSupport(findTeacher, teacherDirectory,
            activeLessonSupport);

    @Test
    void shouldResolveImpersonationIndicatorByActingTeacherId() {
        var realTeacherId = TeacherId.generate();
        var actingTeacherId = TeacherId.generate();
        when(findTeacher.findByTelegramChatId(1L)).thenReturn(Optional.of(realTeacherId));
        when(teacherDirectory.findById(realTeacherId)).thenReturn(Optional.of(
                new TeacherInfo(realTeacherId, "Admin", true)));
        when(teacherDirectory.findById(actingTeacherId)).thenReturn(Optional.of(
                new TeacherInfo(actingTeacherId, "TeacherB", false)));
        when(activeLessonSupport.activeLessons(any())).thenReturn(List.of());

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.put(ACTING_TEACHER_ID, actingTeacherId.value().toString());
        // stale inline-button name must be ignored
        chat.put(ADMIN_SELECTED_TEACHER_NAME, "StaleName");

        var result = support.render(chat);

        assertThat(result).isInstanceOf(ActionResult.TextResponse.class);
        var text = switch (result) {
            case ActionResult.TextResponse response -> response.text();
            default -> "";
        };
        assertThat(text).contains("TeacherB", "Главное меню").doesNotContain("StaleName");
    }

    @Test
    void shouldRenderPlainMenuWhenNoActiveLessons() {
        when(activeLessonSupport.activeLessons(any())).thenReturn(List.of());

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(com.hydroyura.eta.chatbot.domain.chat.ChatState.ACTIVE);

        var result = support.render(chat, 15);

        assertThat(result).isInstanceOfSatisfying(ActionResult.TextResponse.class, response -> {
            assertThat(response.text()).isEqualTo("Главное меню");
            assertThat(response.cleanupMessageId()).isEqualTo(15);
        });
    }

    @Test
    void shouldRenderInlineBlockWithActiveLessonsAndKeepCleanup() {
        var studentId = StudentId.generate();
        var lessonId = LessonId.generate();
        when(activeLessonSupport.activeLessons(any())).thenReturn(List.of(
                new ActiveLesson(lessonId, studentId, "Анна")));

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(com.hydroyura.eta.chatbot.domain.chat.ChatState.ACTIVE);

        var result = support.render(chat, 21);

        assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithInlineKeyboard.class, inline -> {
            assertThat(inline.text()).contains("Главное меню").contains("▶️ Идёт урок: Анна");
            assertThat(inline.cleanupMessageId()).isEqualTo(21);
            assertThat(inline.keyboard()).hasSize(1);
            assertThat(inline.keyboard().get(0)).extracting(ActionResult.InlineButton::callbackData)
                    .containsExactly("lesson:resume:" + lessonId.value(), "lesson:finish:" + lessonId.value());
        });
    }

    @Test
    void shouldRenderMenuWithoutBlockWhenResolverFailureDegradesToEmptyList() {
        // ActiveLessonSupport перехватывает DomainException резолвера и возвращает пустой список
        when(activeLessonSupport.activeLessons(any())).thenReturn(List.of());

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(com.hydroyura.eta.chatbot.domain.chat.ChatState.ACTIVE);

        var result = support.render(chat);

        assertThat(result).isInstanceOf(ActionResult.TextResponse.class);
    }

    @Test
    void shouldRenderImpersonationIndicatorTogetherWithActiveLessonsBlock() {
        var realTeacherId = TeacherId.generate();
        var actingTeacherId = TeacherId.generate();
        when(findTeacher.findByTelegramChatId(1L)).thenReturn(Optional.of(realTeacherId));
        when(teacherDirectory.findById(realTeacherId)).thenReturn(Optional.of(
                new TeacherInfo(realTeacherId, "Admin", true)));
        when(teacherDirectory.findById(actingTeacherId)).thenReturn(Optional.of(
                new TeacherInfo(actingTeacherId, "TeacherB", false)));
        when(activeLessonSupport.activeLessons(any())).thenReturn(List.of(
                new ActiveLesson(LessonId.generate(), StudentId.generate(), "Анна")));

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.put(ACTING_TEACHER_ID, actingTeacherId.value().toString());

        var result = support.renderWithMessage(chat, "✅ Ученик 'Анна' добавлен!");

        assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithInlineKeyboard.class, inline -> {
            assertThat(inline.text()).contains("TeacherB").contains("✅ Ученик 'Анна' добавлен!")
                    .contains("▶️ Идёт урок: Анна");
        });
    }
}
