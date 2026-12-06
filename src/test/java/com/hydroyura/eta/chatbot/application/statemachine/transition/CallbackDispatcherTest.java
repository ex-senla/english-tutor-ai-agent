package com.hydroyura.eta.chatbot.application.statemachine.transition;

import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.view.Callbacks;
import org.junit.jupiter.api.Test;

import static com.hydroyura.eta.chatbot.view.Messages.USE_BUTTONS_BELOW;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class CallbackDispatcherTest {

    private final Chat chat = Chat.ofDefaults(new ChatId(1L));

    @Test
    void exactShouldMatchSinglePartAndRejectExtraParts() {
        var handler = mock(CallbackDispatcher.CallbackHandler.class);
        var dispatcher = CallbackDispatcher.builder()
                .exact(Callbacks.BACK, handler)
                .build();

        dispatcher.dispatch(chat, Action.callback("account:back", 1));

        verify(handler).handle(chat, Action.callback("account:back", 1));
    }

    @Test
    void exactShouldNotMatchWhenPayloadHasExtraParts() {
        var handler = mock(CallbackDispatcher.CallbackHandler.class);
        var dispatcher = CallbackDispatcher.builder()
                .exact(Callbacks.BACK, handler)
                .build();

        var result = dispatcher.dispatch(chat, Action.callback("account:back:x", 1));

        assertThat(result).isEqualTo(new ActionResult.TextResponse(USE_BUTTONS_BELOW));
        verify(handler, never()).handle(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void subActionShouldMatchWithArgumentAndForwardIt() {
        var handler = mock(CallbackDispatcher.CallbackHandler.class);
        var dispatcher = CallbackDispatcher.builder()
                .subAction(Callbacks.TEACHER, handler)
                .build();

        var callback = Action.callback("adm:teacher:123e4567-e89b-12d3-a456-426614174000", 1);
        dispatcher.dispatch(chat, callback);

        verify(handler).handle(chat, callback);
    }

    @Test
    void subActionShouldNotMatchBareTokenWithoutArgument() {
        var handler = mock(CallbackDispatcher.CallbackHandler.class);
        var dispatcher = CallbackDispatcher.builder()
                .subAction(Callbacks.TEACHER, handler)
                .build();

        var result = dispatcher.dispatch(chat, Action.callback("adm:teacher", 1));

        assertThat(result).isEqualTo(new ActionResult.TextResponse(USE_BUTTONS_BELOW));
        verify(handler, never()).handle(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void emptyPayloadShouldFallThroughToDefaultOtherwise() {
        var dispatcher = CallbackDispatcher.builder()
                .exact(Callbacks.TEACHERS, (c, cb) -> new ActionResult.TextResponse("teachers"))
                .build();

        var result = dispatcher.dispatch(chat, Action.callback("adm", 1));

        assertThat(result).isEqualTo(new ActionResult.TextResponse(USE_BUTTONS_BELOW));
    }

    @Test
    void customOtherwiseShouldBeReturned() {
        var dispatcher = CallbackDispatcher.builder()
                .exact(Callbacks.TEACHERS, (c, cb) -> new ActionResult.TextResponse("teachers"))
                .otherwise(new ActionResult.TextResponse("custom"))
                .build();

        var result = dispatcher.dispatch(chat, Action.callback("adm:unknown", 1));

        assertThat(result).isEqualTo(new ActionResult.TextResponse("custom"));
    }

    @Test
    void registrationsShouldBeMatchedInDeclarationOrder() {
        var first = mock(CallbackDispatcher.CallbackHandler.class);
        var second = mock(CallbackDispatcher.CallbackHandler.class);
        var dispatcher = CallbackDispatcher.builder()
                .subAction(Callbacks.TEACHER, first)
                .subAction(Callbacks.TEACHER, second)
                .build();

        var callback = Action.callback("adm:teacher:123", 1);
        dispatcher.dispatch(chat, callback);

        verify(first).handle(chat, callback);
        verify(second, never()).handle(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void exactTwoPartsShouldMatchBackMain() {
        var handler = mock(CallbackDispatcher.CallbackHandler.class);
        var dispatcher = CallbackDispatcher.builder()
                .exact(Callbacks.BACK, Callbacks.MAIN, handler)
                .build();

        var callback = Action.callback("adm:back:main", 1);
        dispatcher.dispatch(chat, callback);

        verify(handler).handle(chat, callback);
    }

    @Test
    void exactTwoPartsShouldNotMatchBackMenu() {
        var handler = mock(CallbackDispatcher.CallbackHandler.class);
        var dispatcher = CallbackDispatcher.builder()
                .exact(Callbacks.BACK, Callbacks.MAIN, handler)
                .build();

        var result = dispatcher.dispatch(chat, Action.callback("adm:back:menu", 1));

        assertThat(result).isEqualTo(new ActionResult.TextResponse(USE_BUTTONS_BELOW));
        verify(handler, never()).handle(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }
}
