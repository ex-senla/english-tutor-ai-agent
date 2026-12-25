package com.hydroyura.eta.chatbot.application.statemachine.transition.admin;

import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.chatbot.view.admin.AdminView;
import com.hydroyura.eta.exercise.api.exercise.ExerciseFeedbackOverview;
import com.hydroyura.eta.exercise.api.exercise.ExerciseFeedbackQuery;
import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.exercise.FeedbackBadView;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class FeedbackCbAdminMenuTransitionTest {

    private final ExerciseFeedbackQuery query = mock(ExerciseFeedbackQuery.class);

    private final AdminGuard guard = mock(AdminGuard.class);

    private final FeedbackCbAdminMenuTransition transition = new FeedbackCbAdminMenuTransition(query, guard);

    private static final ExerciseFeedbackOverview OVERVIEW = new ExerciseFeedbackOverview(
            List.of(new FeedbackBadView(ExerciseId.generate(), "Travel", ExerciseType.FILL_IN_THE_BLANK,
                    Instant.parse("2026-01-01T10:00:00Z"))),
            1L, List.of());

    @Test
    void adminShouldOpenFeedbackSectionAfterGuardCheck() {
        when(guard.isAdmin(org.mockito.ArgumentMatchers.any())).thenReturn(true);
        when(query.overview()).thenReturn(OVERVIEW);
        var chat = chat(ChatState.ADMIN_MENU);

        var result = transition.transit(chat, Action.callback("adm:feedback", 1));

        assertThat(chat.getState()).isEqualTo(ChatState.ADMIN_FEEDBACK);
        assertThat(result).isEqualTo(AdminView.feedback(OVERVIEW));
        verify(query).overview();
        InOrder order = inOrder(guard, query);
        order.verify(guard).isAdmin(chat);
        order.verify(query).overview();
    }

    @Test
    void nonAdminShouldBeDeniedWithoutQueryingOverview() {
        when(guard.isAdmin(org.mockito.ArgumentMatchers.any())).thenReturn(false);
        var chat = chat(ChatState.ADMIN_MENU);

        var result = transition.transit(chat, Action.callback("adm:feedback", 1));

        assertThat(result).isEqualTo(new ActionResult.TextResponse(Messages.ADMIN_ACCESS_DENIED));
        assertThat(chat.getState()).isEqualTo(ChatState.ADMIN_MENU);
        verifyNoInteractions(query);
    }

    @Test
    void queryFailureShouldNotBeSwallowed() {
        when(guard.isAdmin(org.mockito.ArgumentMatchers.any())).thenReturn(true);
        when(query.overview()).thenThrow(new IllegalStateException("db down"));
        var chat = chat(ChatState.ADMIN_MENU);

        assertThatThrownBy(() -> transition.transit(chat, Action.callback("adm:feedback", 1)))
                .isInstanceOf(IllegalStateException.class).hasMessage("db down");
    }

    private static Chat chat(ChatState state) {
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(state);
        return chat;
    }
}
