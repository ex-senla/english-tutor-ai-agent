package com.hydroyura.eta.chatbot.application.statemachine.transition.admin;

import com.hydroyura.eta.chatbot.application.notification.BotNotifier;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.support.api.support.AppendSupportMessage;
import com.hydroyura.eta.support.api.support.CloseSupportThread;
import com.hydroyura.eta.support.api.support.FindSupportMessages;
import com.hydroyura.eta.support.api.support.FindSupportThreads;
import com.hydroyura.eta.support.api.support.SupportMessageValidationException;
import com.hydroyura.eta.support.api.support.SupportThreadHistory;
import com.hydroyura.eta.support.api.support.SupportThreadId;
import com.hydroyura.eta.support.api.support.SupportThreadInfo;
import com.hydroyura.eta.support.api.support.SupportThreadNotFoundException;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.api.student.StudentInfo;
import com.hydroyura.eta.student.api.student.StudentQuery;
import com.hydroyura.eta.teacher.api.teacher.FindTeacher;
import com.hydroyura.eta.teacher.api.teacher.TeacherDirectory;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import com.hydroyura.eta.teacher.api.teacher.TeacherInfo;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.ADMIN_SELECTED_TEACHER_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.ADMIN_SELECTED_TEACHER_NAME;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SUPPORT_THREAD_ID;
import static com.hydroyura.eta.chatbot.view.Messages.ADMIN_ACCESS_DENIED;
import static com.hydroyura.eta.chatbot.view.Messages.ADMIN_THREAD_NOT_FOUND;
import static com.hydroyura.eta.chatbot.view.Messages.SUPPORT_ANSWER_PREFIX;
import static com.hydroyura.eta.chatbot.view.Messages.USE_BUTTONS_BELOW;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminTransitionsTest {

    @Test
    void adminCmdShouldDenyNonAdmin() {
        var findTeacher = mock(FindTeacher.class);
        var teacherDirectory = mock(TeacherDirectory.class);
        var guard = new AdminGuard(findTeacher, teacherDirectory);
        when(findTeacher.findByTelegramChatId(1L)).thenReturn(Optional.empty());

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.ACTIVE);

        var result = new AdminCmdActiveTransition(guard).transit(chat, new Action.Command("/admin"));

        assertThat(result).isInstanceOf(ActionResult.TextResponse.class);
        assertThat(((ActionResult.TextResponse) result).text()).isEqualTo(ADMIN_ACCESS_DENIED);
        assertThat(chat.getState()).isEqualTo(ChatState.ACTIVE);
    }

    @Test
    void actorTeacherIdShouldResolveRealTeacherFromChatId() {
        var findTeacher = mock(FindTeacher.class);
        var teacherDirectory = mock(TeacherDirectory.class);
        var real = TeacherId.generate();
        when(findTeacher.findByTelegramChatId(1L)).thenReturn(Optional.of(real));

        var chat = Chat.ofDefaults(new ChatId(1L));
        var result = new AdminGuard(findTeacher, teacherDirectory).actorTeacherId(chat);

        assertThat(result).contains(real);
    }

    @Test
    void actorTeacherIdShouldReturnEmptyWhenNoTeacher() {
        var findTeacher = mock(FindTeacher.class);
        var teacherDirectory = mock(TeacherDirectory.class);
        when(findTeacher.findByTelegramChatId(1L)).thenReturn(Optional.empty());

        var chat = Chat.ofDefaults(new ChatId(1L));
        var result = new AdminGuard(findTeacher, teacherDirectory).actorTeacherId(chat);

        assertThat(result).isEmpty();
    }

    @Test
    void inputAdminThreadViewShouldPushToThreadOwner() {
        var append = mock(AppendSupportMessage.class);
        var findThreads = mock(FindSupportThreads.class);
        var findMessages = mock(FindSupportMessages.class);
        var teacherDirectory = mock(TeacherDirectory.class);
        var notifier = mock(BotNotifier.class);
        var guard = mock(AdminGuard.class);
        when(guard.isAdmin(any())).thenReturn(true);
        when(guard.actorTeacherId(any())).thenReturn(Optional.of(TeacherId.generate()));

        var teacherId = TeacherId.generate();
        var threadId = SupportThreadId.generate();
        when(findThreads.findById(threadId)).thenReturn(Optional.of(
                new SupportThreadInfo(threadId, teacherId, Instant.now(), Instant.now())));
        when(teacherDirectory.findTelegramChatId(teacherId)).thenReturn(Optional.of(999L));
        when(teacherDirectory.findById(teacherId)).thenReturn(Optional.of(
                new TeacherInfo(teacherId, "B", false)));
        when(findMessages.findByThreadId(threadId, FindSupportMessages.MAX_HISTORY_SIZE))
                .thenReturn(new SupportThreadHistory(List.of(), false));

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.ADMIN_THREAD_VIEW);
        chat.put(SUPPORT_THREAD_ID, threadId.value().toString());

        var transition = new InputAdminThreadViewTransition(append, findThreads, findMessages, teacherDirectory,
                notifier, guard);
        var result = transition.transit(chat, new Action.Input("Проверим"));

        verify(notifier).notify(999L, SUPPORT_ANSWER_PREFIX + "Проверим");
        assertThat(chat.getState()).isEqualTo(ChatState.ADMIN_THREAD_VIEW);
        assertThat(result).isInstanceOf(ActionResult.TextWithInlineKeyboard.class);
    }

    @Test
    void inputAdminThreadViewShouldReturnNotFoundWithoutPush() {
        var append = mock(AppendSupportMessage.class);
        var findThreads = mock(FindSupportThreads.class);
        var findMessages = mock(FindSupportMessages.class);
        var teacherDirectory = mock(TeacherDirectory.class);
        var notifier = mock(BotNotifier.class);
        var guard = mock(AdminGuard.class);
        when(guard.isAdmin(any())).thenReturn(true);

        var threadId = SupportThreadId.generate();
        when(findThreads.findById(threadId)).thenReturn(Optional.empty());

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.ADMIN_THREAD_VIEW);
        chat.put(SUPPORT_THREAD_ID, threadId.value().toString());

        var transition = new InputAdminThreadViewTransition(append, findThreads, findMessages, teacherDirectory,
                notifier, guard);
        var result = transition.transit(chat, new Action.Input("Проверим"));

        assertThat(((ActionResult.TextResponse) result).text()).isEqualTo(ADMIN_THREAD_NOT_FOUND);
        verify(append, never()).append(any());
        verify(notifier, never()).notify(any(), any());
    }

    @Test
    void inputAdminThreadViewShouldDenyNonAdminWithoutAppendOrPush() {
        var append = mock(AppendSupportMessage.class);
        var findThreads = mock(FindSupportThreads.class);
        var findMessages = mock(FindSupportMessages.class);
        var teacherDirectory = mock(TeacherDirectory.class);
        var notifier = mock(BotNotifier.class);
        var guard = mock(AdminGuard.class);
        when(guard.isAdmin(any())).thenReturn(false);

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.ADMIN_THREAD_VIEW);
        chat.put(SUPPORT_THREAD_ID, SupportThreadId.generate().value().toString());

        var transition = new InputAdminThreadViewTransition(append, findThreads, findMessages, teacherDirectory,
                notifier, guard);
        var result = transition.transit(chat, new Action.Input("Проверим"));

        assertThat(((ActionResult.TextResponse) result).text()).isEqualTo(ADMIN_ACCESS_DENIED);
        assertThat(chat.getState()).isEqualTo(ChatState.ADMIN_THREAD_VIEW);
        verify(append, never()).append(any());
        verify(notifier, never()).notify(any(), any());
    }

    @Test
    void inputAdminThreadViewShouldReplyFriendlyOnValidationFailureWithoutPush() {
        var append = mock(AppendSupportMessage.class);
        var findThreads = mock(FindSupportThreads.class);
        var findMessages = mock(FindSupportMessages.class);
        var teacherDirectory = mock(TeacherDirectory.class);
        var notifier = mock(BotNotifier.class);
        var guard = mock(AdminGuard.class);
        when(guard.isAdmin(any())).thenReturn(true);
        when(guard.actorTeacherId(any())).thenReturn(Optional.of(TeacherId.generate()));

        var teacherId = TeacherId.generate();
        var threadId = SupportThreadId.generate();
        when(findThreads.findById(threadId)).thenReturn(Optional.of(
                new SupportThreadInfo(threadId, teacherId, Instant.now(), Instant.now())));
        doThrow(new SupportMessageValidationException("blank")).when(append).append(any());

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.ADMIN_THREAD_VIEW);
        chat.put(SUPPORT_THREAD_ID, threadId.value().toString());

        var transition = new InputAdminThreadViewTransition(append, findThreads, findMessages, teacherDirectory,
                notifier, guard);
        var result = transition.transit(chat, new Action.Input("   "));

        assertThat(((ActionResult.TextResponse) result).text())
                .isEqualTo(Messages.SUPPORT_MESSAGE_VALIDATION_FAILED);
        assertThat(chat.getState()).isEqualTo(ChatState.ADMIN_THREAD_VIEW);
        verify(notifier, never()).notify(any(), any());
        verify(findMessages, never()).findByThreadId(any(), anyInt());
    }

    @Test
    void inputAdminThreadViewShouldFailClosedWhenActorMissing() {
        var append = mock(AppendSupportMessage.class);
        var findThreads = mock(FindSupportThreads.class);
        var findMessages = mock(FindSupportMessages.class);
        var teacherDirectory = mock(TeacherDirectory.class);
        var notifier = mock(BotNotifier.class);
        var guard = mock(AdminGuard.class);
        when(guard.isAdmin(any())).thenReturn(true);
        when(guard.actorTeacherId(any())).thenReturn(Optional.empty());

        var threadId = SupportThreadId.generate();
        when(findThreads.findById(threadId)).thenReturn(Optional.of(
                new SupportThreadInfo(threadId, TeacherId.generate(), Instant.now(), Instant.now())));

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.ADMIN_THREAD_VIEW);
        chat.put(SUPPORT_THREAD_ID, threadId.value().toString());

        var transition = new InputAdminThreadViewTransition(append, findThreads, findMessages, teacherDirectory,
                notifier, guard);

        assertThatThrownBy(() -> transition.transit(chat, new Action.Input("Проверим")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Admin teacher not found");

        verify(append, never()).append(any());
        verify(notifier, never()).notify(any(), any());
    }

    @Test
    void closeThreadViewShouldCloseAndRenderListWithoutPush() {
        var close = mock(CloseSupportThread.class);
        var findThreads = mock(FindSupportThreads.class);
        var teacherDirectory = mock(TeacherDirectory.class);
        var guard = mock(AdminGuard.class);
        when(guard.isAdmin(any())).thenReturn(true);
        when(guard.actorTeacherId(any())).thenReturn(Optional.of(TeacherId.generate()));
        when(findThreads.findAllOpen()).thenReturn(List.of());

        var threadId = SupportThreadId.generate();
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.ADMIN_THREAD_VIEW);
        chat.put(SUPPORT_THREAD_ID, threadId.value().toString());

        var transition = new CloseCbAdminThreadViewTransition(close, findThreads, teacherDirectory, guard);
        var result = transition.transit(chat, Action.callback("adm:closethread:" + threadId.value(), 1));

        verify(close).close(eq(threadId), any());
        assertThat(chat.getState()).isEqualTo(ChatState.ADMIN_THREADS);
        assertThat(chat.contextView()).doesNotContainKey(SUPPORT_THREAD_ID.getValue());
        assertThat(result).isInstanceOf(ActionResult.TextWithInlineKeyboard.class);
    }

    @Test
    void closeThreadViewShouldReturnNotFoundWithoutStateChange() {
        var close = mock(CloseSupportThread.class);
        var findThreads = mock(FindSupportThreads.class);
        var teacherDirectory = mock(TeacherDirectory.class);
        var guard = mock(AdminGuard.class);
        when(guard.isAdmin(any())).thenReturn(true);
        when(guard.actorTeacherId(any())).thenReturn(Optional.of(TeacherId.generate()));
        doThrow(new SupportThreadNotFoundException(SupportThreadId.generate()))
                .when(close).close(any(), any());

        var threadId = SupportThreadId.generate();
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.ADMIN_THREAD_VIEW);
        chat.put(SUPPORT_THREAD_ID, threadId.value().toString());

        var transition = new CloseCbAdminThreadViewTransition(close, findThreads, teacherDirectory, guard);
        var result = transition.transit(chat, Action.callback("adm:closethread:" + threadId.value(), 1));

        assertThat(((ActionResult.TextResponse) result).text()).isEqualTo(ADMIN_THREAD_NOT_FOUND);
        assertThat(chat.getState()).isEqualTo(ChatState.ADMIN_THREAD_VIEW);
        assertThat(chat.contextView()).containsKey(SUPPORT_THREAD_ID.getValue());
        verify(findThreads, never()).findAllOpen();
    }

    @Test
    void closeThreadViewShouldDenyNonAdminWithoutClosing() {
        var close = mock(CloseSupportThread.class);
        var findThreads = mock(FindSupportThreads.class);
        var teacherDirectory = mock(TeacherDirectory.class);
        var guard = mock(AdminGuard.class);
        when(guard.isAdmin(any())).thenReturn(false);

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.ADMIN_THREAD_VIEW);

        var transition = new CloseCbAdminThreadViewTransition(close, findThreads, teacherDirectory, guard);
        var result = transition.transit(chat, Action.callback("adm:closethread:" + SupportThreadId.generate().value(),
                1));

        assertThat(((ActionResult.TextResponse) result).text()).isEqualTo(ADMIN_ACCESS_DENIED);
        assertThat(chat.getState()).isEqualTo(ChatState.ADMIN_THREAD_VIEW);
        verify(close, never()).close(any(), any());
    }

    @Test
    void adminCmdShouldOpenAdminMenuWithoutChangingContext() {
        var findTeacher = mock(FindTeacher.class);
        var teacherDirectory = mock(TeacherDirectory.class);
        when(findTeacher.findByTelegramChatId(1L)).thenReturn(Optional.of(TeacherId.generate()));
        when(teacherDirectory.findById(any())).thenReturn(Optional.of(
                new TeacherInfo(TeacherId.generate(), "Admin", true)));

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.ACTIVE);
        chat.put(SELECTED_STUDENT_ID, "stale");

        var result = new AdminCmdActiveTransition(new AdminGuard(findTeacher, teacherDirectory))
                .transit(chat, new Action.Command("/admin"));

        assertThat(chat.getState()).isEqualTo(ChatState.ADMIN_MENU);
        assertThat(chat.contextView()).containsKey(SELECTED_STUDENT_ID.getValue());
        assertThat(result).isInstanceOf(ActionResult.TextWithInlineKeyboard.class);
    }

    @Test
    void teacherCbShouldOpenReadOnlyTeacherScreenWithOnlyBackButton() {
        var teacherDirectory = mock(TeacherDirectory.class);
        var studentQuery = mock(StudentQuery.class);
        var guard = mock(AdminGuard.class);
        when(guard.isAdmin(any())).thenReturn(true);

        var teacherId = TeacherId.generate();
        var student = new StudentInfo(StudentId.generate(), "Пётр");
        when(teacherDirectory.findById(teacherId)).thenReturn(Optional.of(
                new TeacherInfo(teacherId, "TeacherB", false)));
        when(teacherDirectory.getStudentIds(teacherId)).thenReturn(java.util.Set.of(student.id()));
        when(studentQuery.findStudentsByIds(java.util.Set.of(student.id()))).thenReturn(List.of(student));

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.ADMIN_TEACHERS);

        var result = new TeacherCbAdminTeachersTransition(teacherDirectory, studentQuery, guard)
                .transit(chat, Action.callback("adm:teacher:" + teacherId.value(), 1));

        assertThat(chat.getState()).isEqualTo(ChatState.ADMIN_TEACHER_STUDENTS);
        assertThat(chat.get(ADMIN_SELECTED_TEACHER_ID, String.class)).isEqualTo(teacherId.value().toString());
        assertThat(chat.get(ADMIN_SELECTED_TEACHER_NAME, String.class)).isEqualTo("TeacherB");

        var screen = (ActionResult.TextWithInlineKeyboard) result;
        assertThat(screen.text()).contains("Учитель: TeacherB").contains("• Пётр");
        var buttons = screen.keyboard().stream().flatMap(List::stream).toList();
        assertThat(buttons).extracting(ActionResult.InlineButton::text).containsExactly("🔙 Назад");
        assertThat(buttons).extracting(ActionResult.InlineButton::callbackData).containsExactly("adm:back:teachers");
        assertThat(buttons).allSatisfy(button -> assertThat(button.callbackData()).doesNotContain("adm:imp"));
    }

    @Test
    void teacherCbShouldDenyNonAdmin() {
        var teacherDirectory = mock(TeacherDirectory.class);
        var studentQuery = mock(StudentQuery.class);
        var guard = mock(AdminGuard.class);
        when(guard.isAdmin(any())).thenReturn(false);

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.ADMIN_TEACHERS);
        var contextBefore = chat.contextView();

        var result = new TeacherCbAdminTeachersTransition(teacherDirectory, studentQuery, guard)
                .transit(chat, Action.callback("adm:teacher:" + TeacherId.generate().value(), 1));

        assertThat(((ActionResult.TextResponse) result).text()).isEqualTo(ADMIN_ACCESS_DENIED);
        assertThat(chat.getState()).isEqualTo(ChatState.ADMIN_TEACHERS);
        assertThat(chat.contextView()).isEqualTo(contextBefore);
        verify(teacherDirectory, never()).findById(any());
        verify(studentQuery, never()).findStudentsByIds(any());
    }

    @Test
    void admImpCallbackShouldBeIgnoredOnTeacherScreen() {
        var back = mock(BackCbAdminTransition.class);
        var transition = new AdminTeacherStudentsCbTransition(back);

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.ADMIN_TEACHER_STUDENTS);
        chat.put(ADMIN_SELECTED_TEACHER_NAME, "TeacherB");
        var contextBefore = chat.contextView();

        var result = transition.transit(chat, Action.callback("adm:imp:" + TeacherId.generate().value(), 1));

        assertThat(result).isEqualTo(new ActionResult.TextResponse(USE_BUTTONS_BELOW));
        assertThat(chat.getState()).isEqualTo(ChatState.ADMIN_TEACHER_STUDENTS);
        assertThat(chat.contextView()).isEqualTo(contextBefore);
        verify(back, never()).transit(any(), any());
    }
}
