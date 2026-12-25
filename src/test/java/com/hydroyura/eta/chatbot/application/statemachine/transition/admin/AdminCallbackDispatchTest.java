package com.hydroyura.eta.chatbot.application.statemachine.transition.admin;

import com.hydroyura.eta.chatbot.application.statemachine.transition.ActiveMenuSupport;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.support.api.support.FindSupportThreads;
import com.hydroyura.eta.teacher.api.teacher.TeacherDirectory;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static com.hydroyura.eta.chatbot.view.Messages.USE_BUTTONS_BELOW;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminCallbackDispatchTest {

    private Chat chat;

    @BeforeEach
    void setUp() {
        chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.ADMIN_MENU);
    }

    @Test
    void adminMenuShouldDispatchTeachersThreadsFeedbackAndBackMain() {
        var teachers = mock(TeachersCbAdminTransition.class);
        var threads = mock(ThreadsCbAdminTransition.class);
        var back = mock(BackCbAdminTransition.class);
        var transition = new AdminMenuCbTransition(teachers, threads,
                mock(FeedbackCbAdminMenuTransition.class), back);

        var teachersCallback = Action.callback("adm:teachers", 1);
        transition.transit(chat, teachersCallback);
        verify(teachers).transit(chat, teachersCallback);

        var threadsCallback = Action.callback("adm:threads", 1);
        transition.transit(chat, threadsCallback);
        verify(threads).transit(chat, threadsCallback);

        var feedback = mock(FeedbackCbAdminMenuTransition.class);
        var feedbackDispatcher = new AdminMenuCbTransition(teachers, threads, feedback, back);
        var feedbackCallback = Action.callback("adm:feedback", 1);
        feedbackDispatcher.transit(chat, feedbackCallback);
        verify(feedback).transit(chat, feedbackCallback);

        var backMainCallback = Action.callback("adm:back:main", 1);
        transition.transit(chat, backMainCallback);
        verify(back).transit(chat, backMainCallback);
    }

    @Test
    void adminMenuShouldFallBackOnBackMenu() {
        var teachers = mock(TeachersCbAdminTransition.class);
        var threads = mock(ThreadsCbAdminTransition.class);
        var back = mock(BackCbAdminTransition.class);
        var transition = new AdminMenuCbTransition(teachers, threads,
                mock(FeedbackCbAdminMenuTransition.class), back);

        var result = transition.transit(chat, Action.callback("adm:back:menu", 1));

        assertThat(result).isEqualTo(new ActionResult.TextResponse(USE_BUTTONS_BELOW));
        verify(back, never()).transit(any(), any());
    }

    @Test
    void adminTeachersShouldDispatchTeacherAndBackMenu() {
        var teacher = mock(TeacherCbAdminTeachersTransition.class);
        var back = mock(BackCbAdminTransition.class);
        var transition = new AdminTeachersCbTransition(teacher, back);

        var teacherCallback = Action.callback("adm:teacher:123e4567-e89b-12d3-a456-426614174000", 1);
        transition.transit(chat, teacherCallback);
        verify(teacher).transit(chat, teacherCallback);

        var backCallback = Action.callback("adm:back:menu", 1);
        transition.transit(chat, backCallback);
        verify(back).transit(chat, backCallback);
    }

    @Test
    void adminTeachersShouldFallBackOnUnknown() {
        var teacher = mock(TeacherCbAdminTeachersTransition.class);
        var back = mock(BackCbAdminTransition.class);
        var transition = new AdminTeachersCbTransition(teacher, back);

        var result = transition.transit(chat, Action.callback("adm:unknown", 1));

        assertThat(result).isEqualTo(new ActionResult.TextResponse(USE_BUTTONS_BELOW));
        verify(teacher, never()).transit(any(), any());
        verify(back, never()).transit(any(), any());
    }

    @Test
    void adminTeacherStudentsShouldDispatchBackTeachersOnly() {
        var back = mock(BackCbAdminTransition.class);
        var transition = new AdminTeacherStudentsCbTransition(back);

        var backCallback = Action.callback("adm:back:teachers", 1);
        transition.transit(chat, backCallback);
        verify(back).transit(chat, backCallback);
    }

    @Test
    void adminTeacherStudentsShouldFallBackOnUnknownAndStaleImp() {
        var back = mock(BackCbAdminTransition.class);
        var transition = new AdminTeacherStudentsCbTransition(back);

        for (var raw : List.of("adm:unknown", "adm:imp:123e4567-e89b-12d3-a456-426614174000")) {
            var result = transition.transit(chat, Action.callback(raw, 1));

            assertThat(result).isEqualTo(new ActionResult.TextResponse(USE_BUTTONS_BELOW));
        }
        verify(back, never()).transit(any(), any());
    }

    @Test
    void admImpCallbackShouldFallBackInEveryAdminState() {
        var transitions = List.of(
                new AdminMenuCbTransition(mock(TeachersCbAdminTransition.class),
                        mock(ThreadsCbAdminTransition.class), mock(FeedbackCbAdminMenuTransition.class),
                        mock(BackCbAdminTransition.class)),
                new AdminTeachersCbTransition(mock(TeacherCbAdminTeachersTransition.class),
                        mock(BackCbAdminTransition.class)),
                new AdminTeacherStudentsCbTransition(mock(BackCbAdminTransition.class)),
                new AdminThreadsCbTransition(mock(ThreadCbAdminThreadsTransition.class),
                        mock(BackCbAdminTransition.class)),
                new AdminThreadViewCbTransition(mock(CloseCbAdminThreadViewTransition.class),
                        mock(BackCbAdminTransition.class)));
        var callback = Action.callback("adm:imp:123e4567-e89b-12d3-a456-426614174000", 1);

        for (var transition : transitions) {
            var stateBefore = chat.getState();
            var contextBefore = chat.contextView();

            var result = transition.transit(chat, callback);

            assertThat(result).isEqualTo(new ActionResult.TextResponse(USE_BUTTONS_BELOW));
            assertThat(chat.getState()).isEqualTo(stateBefore);
            assertThat(chat.contextView()).isEqualTo(contextBefore);
        }
    }

    @Test
    void adminThreadsShouldDispatchThreadAndBackMenu() {
        var thread = mock(ThreadCbAdminThreadsTransition.class);
        var back = mock(BackCbAdminTransition.class);
        var transition = new AdminThreadsCbTransition(thread, back);

        var threadCallback = Action.callback("adm:thread:123e4567-e89b-12d3-a456-426614174000", 1);
        transition.transit(chat, threadCallback);
        verify(thread).transit(chat, threadCallback);

        var backCallback = Action.callback("adm:back:menu", 1);
        transition.transit(chat, backCallback);
        verify(back).transit(chat, backCallback);
    }

    @Test
    void adminThreadsShouldFallBackOnUnknown() {
        var thread = mock(ThreadCbAdminThreadsTransition.class);
        var back = mock(BackCbAdminTransition.class);
        var transition = new AdminThreadsCbTransition(thread, back);

        var result = transition.transit(chat, Action.callback("adm:unknown", 1));

        assertThat(result).isEqualTo(new ActionResult.TextResponse(USE_BUTTONS_BELOW));
        verify(thread, never()).transit(any(), any());
        verify(back, never()).transit(any(), any());
    }

    @Test
    void backCbAdminShouldReturnToActiveOnBackMain() {
        var activeMenuSupport = mock(ActiveMenuSupport.class);
        when(activeMenuSupport.render(chat)).thenReturn(new ActionResult.TextResponse("active-menu"));
        var transition = backTransition(activeMenuSupport);

        chat.updateState(ChatState.ADMIN_THREAD_VIEW);

        var result = transition.transit(chat, Action.callback("adm:back:main", 1));

        assertThat(chat.getState()).isEqualTo(ChatState.ACTIVE);
        assertThat(result).isEqualTo(new ActionResult.TextResponse("active-menu"));
    }

    @Test
    void backCbAdminShouldReturnToMenuOnBackMenu() {
        var transition = backTransition(mock(ActiveMenuSupport.class));

        chat.updateState(ChatState.ADMIN_THREAD_VIEW);

        var result = transition.transit(chat, Action.callback("adm:back:menu", 1));

        assertThat(chat.getState()).isEqualTo(ChatState.ADMIN_MENU);
        assertThat(result).isInstanceOf(ActionResult.TextWithInlineKeyboard.class);
    }

    @Test
    void backCbAdminShouldReturnToTeachersOnBackTeachers() {
        var teacherDirectory = mock(TeacherDirectory.class);
        when(teacherDirectory.findAll()).thenReturn(List.of());
        var transition = new BackCbAdminTransition(mock(ActiveMenuSupport.class), teacherDirectory,
                mock(FindSupportThreads.class), adminGuard());

        chat.updateState(ChatState.ADMIN_THREAD_VIEW);

        var result = transition.transit(chat, Action.callback("adm:back:teachers", 1));

        assertThat(chat.getState()).isEqualTo(ChatState.ADMIN_TEACHERS);
        assertThat(result).isInstanceOf(ActionResult.TextWithInlineKeyboard.class);
    }

    @Test
    void backCbAdminShouldReturnToThreadsOnBackThreads() {
        var findThreads = mock(FindSupportThreads.class);
        when(findThreads.findAllOpen()).thenReturn(List.of());
        var transition = new BackCbAdminTransition(mock(ActiveMenuSupport.class), mock(TeacherDirectory.class),
                findThreads, adminGuard());

        chat.updateState(ChatState.ADMIN_THREAD_VIEW);

        var result = transition.transit(chat, Action.callback("adm:back:threads", 1));

        assertThat(chat.getState()).isEqualTo(ChatState.ADMIN_THREADS);
        assertThat(result).isInstanceOf(ActionResult.TextWithInlineKeyboard.class);
    }

    @Test
    void backCbAdminShouldFallBackOnUnknownTarget() {
        var transition = backTransition(mock(ActiveMenuSupport.class));

        chat.updateState(ChatState.ADMIN_THREAD_VIEW);

        var result = transition.transit(chat, Action.callback("adm:back:unknown", 1));

        assertThat(result).isEqualTo(new ActionResult.TextResponse(USE_BUTTONS_BELOW));
        assertThat(chat.getState()).isEqualTo(ChatState.ADMIN_THREAD_VIEW);
    }

    @Test
    void backCbAdminShouldFallBackOnMissingTarget() {
        var transition = backTransition(mock(ActiveMenuSupport.class));

        chat.updateState(ChatState.ADMIN_THREAD_VIEW);

        var result = transition.transit(chat, Action.callback("adm:back", 1));

        assertThat(result).isEqualTo(new ActionResult.TextResponse(USE_BUTTONS_BELOW));
        assertThat(chat.getState()).isEqualTo(ChatState.ADMIN_THREAD_VIEW);
    }

    @Test
    void backCbAdminShouldFallBackOnExtraTail() {
        var transition = backTransition(mock(ActiveMenuSupport.class));

        chat.updateState(ChatState.ADMIN_THREAD_VIEW);

        var result = transition.transit(chat, Action.callback("adm:back:main:extra", 1));

        assertThat(result).isEqualTo(new ActionResult.TextResponse(USE_BUTTONS_BELOW));
        assertThat(chat.getState()).isEqualTo(ChatState.ADMIN_THREAD_VIEW);
    }

    @Test
    void adminThreadViewShouldDispatchCloseAndBackThreads() {
        var close = mock(CloseCbAdminThreadViewTransition.class);
        var back = mock(BackCbAdminTransition.class);
        var transition = new AdminThreadViewCbTransition(close, back);

        var closeCallback = Action.callback("adm:closethread:123e4567-e89b-12d3-a456-426614174000", 1);
        transition.transit(chat, closeCallback);
        verify(close).transit(chat, closeCallback);

        var backCallback = Action.callback("adm:back:threads", 1);
        transition.transit(chat, backCallback);
        verify(back).transit(chat, backCallback);
    }

    @Test
    void adminThreadViewShouldFallBackOnUnknown() {
        var close = mock(CloseCbAdminThreadViewTransition.class);
        var back = mock(BackCbAdminTransition.class);
        var transition = new AdminThreadViewCbTransition(close, back);

        var result = transition.transit(chat, Action.callback("adm:unknown", 1));

        assertThat(result).isEqualTo(new ActionResult.TextResponse(USE_BUTTONS_BELOW));
        verify(close, never()).transit(any(), any());
        verify(back, never()).transit(any(), any());
    }

    @Test
    void adminThreadViewShouldFallBackOnCloseWithoutId() {
        var close = mock(CloseCbAdminThreadViewTransition.class);
        var back = mock(BackCbAdminTransition.class);
        var transition = new AdminThreadViewCbTransition(close, back);

        var result = transition.transit(chat, Action.callback("adm:closethread", 1));

        assertThat(result).isEqualTo(new ActionResult.TextResponse(USE_BUTTONS_BELOW));
        verify(close, never()).transit(any(), any());
    }

    private BackCbAdminTransition backTransition(ActiveMenuSupport activeMenuSupport) {
        return new BackCbAdminTransition(activeMenuSupport, mock(TeacherDirectory.class),
                mock(FindSupportThreads.class), adminGuard());
    }

    private AdminGuard adminGuard() {
        var guard = mock(AdminGuard.class);
        when(guard.isAdmin(any())).thenReturn(true);
        return guard;
    }
}
