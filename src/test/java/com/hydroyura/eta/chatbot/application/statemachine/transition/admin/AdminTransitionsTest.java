package com.hydroyura.eta.chatbot.application.statemachine.transition.admin;

import com.hydroyura.eta.audit.api.audit.AdminAuditAction;
import com.hydroyura.eta.audit.api.audit.AdminAuditTargetType;
import com.hydroyura.eta.audit.api.audit.RecordAdminAudit;
import com.hydroyura.eta.audit.api.audit.RecordAdminAuditCommand;
import com.hydroyura.eta.chatbot.application.notification.BotNotifier;
import com.hydroyura.eta.chatbot.application.statemachine.transition.ActiveMenuSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.ActingTeacherResolver;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.chatbot.view.menu.MenuView;
import com.hydroyura.eta.support.api.support.AppendSupportMessage;
import com.hydroyura.eta.support.api.support.CloseSupportThread;
import com.hydroyura.eta.support.api.support.FindSupportMessages;
import com.hydroyura.eta.support.api.support.FindSupportThreads;
import com.hydroyura.eta.support.api.support.SupportMessageValidationException;
import com.hydroyura.eta.support.api.support.SupportThreadHistory;
import com.hydroyura.eta.support.api.support.SupportThreadId;
import com.hydroyura.eta.support.api.support.SupportThreadInfo;
import com.hydroyura.eta.support.api.support.SupportThreadNotFoundException;
import com.hydroyura.eta.teacher.api.teacher.FindTeacher;
import com.hydroyura.eta.teacher.api.teacher.TeacherDirectory;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import com.hydroyura.eta.teacher.api.teacher.TeacherInfo;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.ACTING_TEACHER_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.ADMIN_SELECTED_TEACHER_NAME;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SUPPORT_THREAD_ID;
import static com.hydroyura.eta.chatbot.view.Messages.ADMIN_ACCESS_DENIED;
import static com.hydroyura.eta.chatbot.view.Messages.ADMIN_THREAD_NOT_FOUND;
import static com.hydroyura.eta.chatbot.view.Messages.SUPPORT_ANSWER_PREFIX;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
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
    void adminCmdShouldOpenAdminMenuAndResetImpersonation() {
        var findTeacher = mock(FindTeacher.class);
        var teacherDirectory = mock(TeacherDirectory.class);
        when(findTeacher.findByTelegramChatId(1L)).thenReturn(Optional.of(TeacherId.generate()));
        when(teacherDirectory.findById(any())).thenReturn(Optional.of(
                new TeacherInfo(TeacherId.generate(), "Admin", true)));

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.ACTIVE);
        chat.put(ACTING_TEACHER_ID, TeacherId.generate().value().toString());

        var result = new AdminCmdActiveTransition(new AdminGuard(findTeacher, teacherDirectory))
                .transit(chat, new Action.Command("/admin"));

        assertThat(chat.getState()).isEqualTo(ChatState.ADMIN_MENU);
        assertThat(chat.contextView()).doesNotContainKey(ACTING_TEACHER_ID.getValue());
        assertThat(result).isInstanceOf(ActionResult.TextWithInlineKeyboard.class);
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
    void impersonationExitShouldReturnAdminMenuWhenActive() {
        var resolver = mock(ActingTeacherResolver.class);
        var adminGuard = mock(AdminGuard.class);
        var record = mock(RecordAdminAudit.class);
        when(resolver.isImpersonating(any())).thenReturn(true);
        when(adminGuard.actorTeacherId(any())).thenReturn(Optional.of(TeacherId.generate()));

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.ACTIVE);
        chat.put(ACTING_TEACHER_ID, TeacherId.generate().value().toString());

        var result = new ImpersonationExitCmdActiveTransition(resolver, adminGuard, record)
                .transit(chat, new Action.Command("/cancel"));

        assertThat(chat.getState()).isEqualTo(ChatState.ADMIN_MENU);
        assertThat(chat.contextView()).doesNotContainKey(ACTING_TEACHER_ID.getValue());
        assertThat(result).isInstanceOf(ActionResult.TextWithInlineKeyboard.class);
        verify(record).record(any());
    }

    @Test
    void impersonationExitShouldBeNoOpWithoutImpersonation() {
        var resolver = mock(ActingTeacherResolver.class);
        var adminGuard = mock(AdminGuard.class);
        var record = mock(RecordAdminAudit.class);
        when(resolver.isImpersonating(any())).thenReturn(false);

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.ACTIVE);

        var result = new ImpersonationExitCmdActiveTransition(resolver, adminGuard, record)
                .transit(chat, new Action.Command("/cancel"));

        assertThat(chat.getState()).isEqualTo(ChatState.ACTIVE);
        assertThat(result).isInstanceOf(ActionResult.TextResponse.class);
        verify(record, never()).record(any());
    }

    @Test
    void impersonationExitShouldRecordEndWithRealActorAndTargetBeforeMutation() {
        var resolver = mock(ActingTeacherResolver.class);
        var adminGuard = mock(AdminGuard.class);
        var record = mock(RecordAdminAudit.class);
        when(resolver.isImpersonating(any())).thenReturn(true);

        var acting = TeacherId.generate();
        var real = TeacherId.generate();
        when(adminGuard.actorTeacherId(any())).thenReturn(Optional.of(real));

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.ACTIVE);
        chat.put(ACTING_TEACHER_ID, acting.value().toString());

        var transition = new ImpersonationExitCmdActiveTransition(resolver, adminGuard, record);
        var result = transition.transit(chat, new Action.Command("/cancel"));

        var audit = ArgumentCaptor.forClass(RecordAdminAuditCommand.class);
        InOrder order = inOrder(record);
        order.verify(record).record(audit.capture());
        assertThat(audit.getValue().actorTeacherId()).isEqualTo(real);
        assertThat(audit.getValue().action()).isEqualTo(AdminAuditAction.IMPERSONATION_END);
        assertThat(audit.getValue().targetType()).isEqualTo(AdminAuditTargetType.TEACHER);
        assertThat(audit.getValue().targetId()).isEqualTo(acting.value());
        assertThat(audit.getValue().metadata()).isNull();

        assertThat(chat.contextView()).doesNotContainKey(ACTING_TEACHER_ID.getValue());
        assertThat(chat.getState()).isEqualTo(ChatState.ADMIN_MENU);
        assertThat(result).isInstanceOf(ActionResult.TextWithInlineKeyboard.class);
    }

    @Test
    void impersonationExitShouldFailClosedWhenActorMissing() {
        var resolver = mock(ActingTeacherResolver.class);
        var adminGuard = mock(AdminGuard.class);
        var record = mock(RecordAdminAudit.class);
        when(resolver.isImpersonating(any())).thenReturn(true);
        when(adminGuard.actorTeacherId(any())).thenReturn(Optional.empty());

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.ACTIVE);
        var acting = TeacherId.generate().value().toString();
        chat.put(ACTING_TEACHER_ID, acting);

        var transition = new ImpersonationExitCmdActiveTransition(resolver, adminGuard, record);

        assertThatThrownBy(() -> transition.transit(chat, new Action.Command("/cancel")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Admin teacher not found");

        verify(record, never()).record(any());
        assertThat(chat.get(ACTING_TEACHER_ID, String.class)).isEqualTo(acting);
        assertThat(chat.getState()).isEqualTo(ChatState.ACTIVE);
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
    void impersonateShouldWriteActingTeacherAndClearStudentKeys() {
        var findTeacher = mock(FindTeacher.class);
        var teacherDirectory = mock(TeacherDirectory.class);
        when(findTeacher.findByTelegramChatId(1L)).thenReturn(Optional.of(TeacherId.generate()));
        when(teacherDirectory.findById(any())).thenReturn(Optional.of(
                new TeacherInfo(TeacherId.generate(), "Admin", true)));
        var activeMenuSupport = mock(ActiveMenuSupport.class);
        when(activeMenuSupport.render(any())).thenReturn(MenuView.activeMenu());
        var record = mock(RecordAdminAudit.class);

        var teacherId = TeacherId.generate();
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.ADMIN_TEACHER_STUDENTS);
        chat.put(ADMIN_SELECTED_TEACHER_NAME, "B");
        chat.put(SELECTED_STUDENT_ID, "stale");

        var transition = new ImpersonateCbAdminTransition(new AdminGuard(findTeacher, teacherDirectory),
                activeMenuSupport, record);
        var result = transition.transit(chat, Action.callback("adm" + ":" + "imp:" + teacherId.value(), 1));

        assertThat(chat.getState()).isEqualTo(ChatState.ACTIVE);
        assertThat(chat.get(ACTING_TEACHER_ID, String.class)).isEqualTo(teacherId.value().toString());
        assertThat(chat.contextView()).doesNotContainKey(SELECTED_STUDENT_ID.getValue());
        assertThat(result).isInstanceOf(ActionResult.TextResponse.class);

        var audit = ArgumentCaptor.forClass(RecordAdminAuditCommand.class);
        verify(record).record(audit.capture());
        assertThat(audit.getValue().action()).isEqualTo(AdminAuditAction.IMPERSONATION_START);
        assertThat(audit.getValue().targetType()).isEqualTo(AdminAuditTargetType.TEACHER);
        assertThat(audit.getValue().targetId()).isEqualTo(teacherId.value());
    }

    @Test
    void impersonateShouldRecordAuditBeforeMutation() {
        var findTeacher = mock(FindTeacher.class);
        var teacherDirectory = mock(TeacherDirectory.class);
        var real = TeacherId.generate();
        when(findTeacher.findByTelegramChatId(1L)).thenReturn(Optional.of(real));
        when(teacherDirectory.findById(any())).thenReturn(Optional.of(
                new TeacherInfo(real, "Admin", true)));
        var activeMenuSupport = mock(ActiveMenuSupport.class);
        when(activeMenuSupport.render(any())).thenReturn(MenuView.activeMenu());
        var record = mock(RecordAdminAudit.class);

        var teacherId = TeacherId.generate();
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.ADMIN_TEACHER_STUDENTS);

        var transition = new ImpersonateCbAdminTransition(new AdminGuard(findTeacher, teacherDirectory),
                activeMenuSupport, record);
        transition.transit(chat, Action.callback("adm:imp:" + teacherId.value(), 1));

        var audit = ArgumentCaptor.forClass(RecordAdminAuditCommand.class);
        InOrder order = inOrder(record);
        order.verify(record).record(audit.capture());
        assertThat(audit.getValue().actorTeacherId()).isEqualTo(real);
        assertThat(audit.getValue().action()).isEqualTo(AdminAuditAction.IMPERSONATION_START);
        assertThat(audit.getValue().targetType()).isEqualTo(AdminAuditTargetType.TEACHER);
        assertThat(audit.getValue().targetId()).isEqualTo(teacherId.value());
        assertThat(audit.getValue().metadata()).isNull();

        assertThat(chat.getState()).isEqualTo(ChatState.ACTIVE);
        assertThat(chat.get(ACTING_TEACHER_ID, String.class)).isEqualTo(teacherId.value().toString());
    }

    @Test
    void impersonateShouldNotRecordAuditWhenDenied() {
        var findTeacher = mock(FindTeacher.class);
        var teacherDirectory = mock(TeacherDirectory.class);
        when(findTeacher.findByTelegramChatId(1L)).thenReturn(Optional.empty());
        var activeMenuSupport = mock(ActiveMenuSupport.class);
        var record = mock(RecordAdminAudit.class);

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.ADMIN_TEACHER_STUDENTS);

        var transition = new ImpersonateCbAdminTransition(new AdminGuard(findTeacher, teacherDirectory),
                activeMenuSupport, record);
        var result = transition.transit(chat, Action.callback("adm:imp:" + TeacherId.generate().value(), 1));

        assertThat(((ActionResult.TextResponse) result).text()).isEqualTo(ADMIN_ACCESS_DENIED);
        assertThat(chat.getState()).isEqualTo(ChatState.ADMIN_TEACHER_STUDENTS);
        verify(record, never()).record(any());
    }

    @Test
    void impersonateShouldNotMutateChatWhenAuditFails() {
        var findTeacher = mock(FindTeacher.class);
        var teacherDirectory = mock(TeacherDirectory.class);
        when(findTeacher.findByTelegramChatId(1L)).thenReturn(Optional.of(TeacherId.generate()));
        when(teacherDirectory.findById(any())).thenReturn(Optional.of(
                new TeacherInfo(TeacherId.generate(), "Admin", true)));
        var activeMenuSupport = mock(ActiveMenuSupport.class);
        var record = mock(RecordAdminAudit.class);
        doThrow(new RuntimeException("audit failure")).when(record).record(any());

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.ADMIN_TEACHER_STUDENTS);

        var transition = new ImpersonateCbAdminTransition(new AdminGuard(findTeacher, teacherDirectory),
                activeMenuSupport, record);

        assertThatThrownBy(() -> transition.transit(chat,
                Action.callback("adm:imp:" + TeacherId.generate().value(), 1)))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("audit failure");

        assertThat(chat.getState()).isEqualTo(ChatState.ADMIN_TEACHER_STUDENTS);
        assertThat(chat.contextView()).doesNotContainKey(ACTING_TEACHER_ID.getValue());
    }

    @Test
    void impersonationExitShouldNotMutateChatWhenAuditFails() {
        var resolver = mock(ActingTeacherResolver.class);
        var adminGuard = mock(AdminGuard.class);
        var record = mock(RecordAdminAudit.class);
        when(resolver.isImpersonating(any())).thenReturn(true);
        when(adminGuard.actorTeacherId(any())).thenReturn(Optional.of(TeacherId.generate()));
        doThrow(new RuntimeException("audit failure")).when(record).record(any());

        var acting = TeacherId.generate().value().toString();
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.ACTIVE);
        chat.put(ACTING_TEACHER_ID, acting);

        var transition = new ImpersonationExitCmdActiveTransition(resolver, adminGuard, record);

        assertThatThrownBy(() -> transition.transit(chat, new Action.Command("/cancel")))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("audit failure");

        assertThat(chat.getState()).isEqualTo(ChatState.ACTIVE);
        assertThat(chat.get(ACTING_TEACHER_ID, String.class)).isEqualTo(acting);
    }
}
