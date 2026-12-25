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
    void shouldNeverRenderImpersonationIndicatorOrStaleTeacherName() {
        var realTeacherId = TeacherId.generate();
        when(findTeacher.findByTelegramChatId(1L)).thenReturn(Optional.of(realTeacherId));
        when(teacherDirectory.findById(realTeacherId)).thenReturn(Optional.of(
                new TeacherInfo(realTeacherId, "Admin", true)));
        when(activeLessonSupport.activeLessons(any())).thenReturn(List.of());

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.put(ADMIN_SELECTED_TEACHER_NAME, "StaleName");

        var result = support.render(chat);

        assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithInlineKeyboard.class, menu -> assertThat(
                menu.text()).isEqualTo(com.hydroyura.eta.chatbot.view.menu.MenuView.MENU_TITLE).doesNotContain("Admin",
                        "StaleName", "от имени",
                        "Работа от имени"));
    }

    @Test
    void shouldRenderQuickButtonsWhenNoActiveLessons() {
        when(activeLessonSupport.activeLessons(any())).thenReturn(List.of());

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(com.hydroyura.eta.chatbot.domain.chat.ChatState.ACTIVE);

        var result = support.render(chat, 15);

        assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithInlineKeyboard.class, menu -> {
            assertThat(menu.text()).isEqualTo(com.hydroyura.eta.chatbot.view.menu.MenuView.MENU_TITLE);
            assertThat(menu.cleanupMessageId()).isEqualTo(15);
            assertThat(menu.keyboard()).hasSize(2);
            assertThat(menu.keyboard().get(0)).extracting(ActionResult.InlineButton::callbackData)
                    .containsExactly("mainmenu:list", "mainmenu:new");
            assertThat(menu.keyboard().get(1)).extracting(ActionResult.InlineButton::callbackData)
                    .containsExactly("mainmenu:find", "mainmenu:account");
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
            assertThat(inline.text()).contains(com.hydroyura.eta.chatbot.view.menu.MenuView.MENU_TITLE).contains(
                    "▶ Идёт урок: Анна")
                    .doesNotContain("Работа от имени");
            assertThat(inline.cleanupMessageId()).isEqualTo(21);
            assertThat(inline.keyboard()).hasSize(3);
            assertThat(inline.keyboard().get(0)).extracting(ActionResult.InlineButton::callbackData)
                    .containsExactly("lesson:resume:" + lessonId.value(), "lesson:finish:" + lessonId.value());
            assertThat(inline.keyboard().get(1)).extracting(ActionResult.InlineButton::callbackData)
                    .containsExactly("mainmenu:list", "mainmenu:new");
            assertThat(inline.keyboard().get(2)).extracting(ActionResult.InlineButton::callbackData)
                    .containsExactly("mainmenu:find", "mainmenu:account");
        });
    }

    @Test
    void shouldRenderMessageWithExtraRowsAfterQuickButtons() {
        when(activeLessonSupport.activeLessons(any())).thenReturn(List.of());

        var chat = Chat.ofDefaults(new ChatId(1L));

        var result = support.renderWithMessage(chat, "✅ Ученик 'Анна' добавлен",
                List.of(List.of(com.hydroyura.eta.chatbot.view.videos.VideoView.entryButton())));

        assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithInlineKeyboard.class, inline -> {
            assertThat(inline.text()).contains("✅ Ученик 'Анна' добавлен")
                    .contains(com.hydroyura.eta.chatbot.view.menu.MenuView.MENU_TITLE);
            assertThat(inline.keyboard()).hasSize(3);
            assertThat(inline.keyboard().get(0)).extracting(ActionResult.InlineButton::callbackData)
                    .containsExactly("mainmenu:list", "mainmenu:new");
            assertThat(inline.keyboard().get(1)).extracting(ActionResult.InlineButton::callbackData)
                    .containsExactly("mainmenu:find", "mainmenu:account");
            assertThat(inline.keyboard().get(2)).extracting(ActionResult.InlineButton::callbackData)
                    .containsExactly("videos:menu");
        });
    }

    @Test
    void shouldRenderMenuWithMessageAndBlockWithoutIndicator() {
        when(activeLessonSupport.activeLessons(any())).thenReturn(List.of(
                new ActiveLesson(LessonId.generate(), StudentId.generate(), "Анна")));

        var chat = Chat.ofDefaults(new ChatId(1L));

        var result = support.renderWithMessage(chat, "✅ Ученик 'Анна' добавлен");

        assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithInlineKeyboard.class, inline -> {
            assertThat(inline.text()).contains(com.hydroyura.eta.chatbot.view.menu.MenuView.MENU_TITLE).contains(
                    "✅ Ученик 'Анна' добавлен")
                    .contains("▶ Идёт урок: Анна").doesNotContain("Работа от имени", "от имени");
        });
    }
}
